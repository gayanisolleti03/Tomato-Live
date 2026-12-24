import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.regex.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 200 orders and 100 moving riders against a running app.
 * Run: java scripts/Simulator.java [url]   (needs PAYMENT_WEBHOOK_SECRET and EVAL_HOOKS_ENABLED=true on the app)
 */
public class Simulator {
    static final int RIDERS = 100, ORDERS = 200, CAPACITY = 2;
    static final double LAT = 17.385, LNG = 78.4867;
    static final HttpClient HTTP = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10)).build();
    static String url, secret;

    static final Set<String> ours = ConcurrentHashMap.newKeySet();       // orders this run created
    static final Set<String> delivered = ConcurrentHashMap.newKeySet();
    static final Map<String, String> owner = new ConcurrentHashMap<>();   // order -> rider
    static final Map<String, Long> readyAt = new ConcurrentHashMap<>();
    static final Queue<Long> waits = new ConcurrentLinkedQueue<>();
    static final AtomicInteger doubles = new AtomicInteger(), overloads = new AtomicInteger(), errors = new AtomicInteger();
    static volatile boolean running = true;

    record Reply(int status, String body) {}
    record Actor(String id, String token) {}

    static Reply send(String method, String path, String token, String body, String... headers) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url + path)).timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (headers.length > 0) request.headers(headers);
        var response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.body());
    }

    static Reply expectOk(Reply reply, String step) {
        if (reply.status() >= 300) throw new IllegalStateException(step + " -> " + reply.status() + " " + reply.body());
        return reply;
    }

    static String field(String json, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        if (!m.find()) throw new IllegalStateException("No " + name + " in " + json);
        return m.group(1);
    }

    static List<Actor> actors(String json, String group) {
        Matcher array = Pattern.compile("\"" + group + "\"\\s*:\\s*\\[(.*?)\\]").matcher(json);
        if (!array.find()) throw new IllegalStateException("No " + group);
        Matcher object = Pattern.compile("\\{[^}]*\\}").matcher(array.group(1));
        List<Actor> list = new ArrayList<>();
        while (object.find()) list.add(new Actor(field(object.group(), "id"), field(object.group(), "token")));
        return list;
    }

    static void setStatus(String orderId, String token, String status) throws Exception {
        expectOk(send("POST", "/api/orders/" + orderId + "/status", token, "{\"status\":\"" + status + "\"}"), status);
    }

    static void pay(String orderId) throws Exception {
        String body = "{\"id\":\"evt_" + UUID.randomUUID() + "\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + orderId + "\",\"amount\":500}}";
        long time = Instant.now().getEpochSecond();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = HexFormat.of().formatHex(mac.doFinal((time + "." + body).getBytes(StandardCharsets.UTF_8)));
        expectOk(send("POST", "/api/payments/webhook", null, body, "X-Signature", "t=" + time + ",v1=" + signature), "pay");
    }

    static void placeOrder(Actor customer, Actor restaurant) {
        try {
            String body = "{\"restaurant_id\":\"" + restaurant.id()
                    + "\",\"items\":[{\"name\":\"Biryani\",\"quantity\":2,\"price\":250}]}";
            String id = field(expectOk(send("POST", "/api/orders", customer.token(), body,
                    "Idempotency-Key", UUID.randomUUID().toString()), "create").body(), "id");
            ours.add(id);
            pay(id);
            setStatus(id, restaurant.token(), "ACCEPTED");
            readyAt.put(id, System.currentTimeMillis());
            setStatus(id, restaurant.token(), "READY");
        } catch (Exception e) {
            problem(e);
        }
    }

    /** One thread per rider: move every 5 seconds, accept offers, deliver. */
    static void ride(Actor rider) {
        Map<String, Long> carrying = new HashMap<>();   // order -> time to deliver it
        double lat = LAT + (Math.random() - 0.5) / 100, lng = LNG + (Math.random() - 0.5) / 100;
        long lastPing = 0;
        while (running) {
            try {
                long now = System.currentTimeMillis();
                if (now - lastPing >= 5000) {
                    lat += (Math.random() - 0.5) / 1000;
                    lng += (Math.random() - 0.5) / 1000;
                    expectOk(send("POST", "/api/riders/" + rider.id() + "/location", rider.token(),
                            "{\"lat\":" + lat + ",\"lng\":" + lng + "}"), "location");
                    lastPing = now;
                }
                String offers = expectOk(send("GET", "/api/riders/" + rider.id() + "/offers", rider.token(), null), "offers").body();
                Matcher m = Pattern.compile("\\{[^{}]*\"offer_id\"[^{}]*\\}").matcher(offers);
                while (m.find()) {
                    String orderId = field(m.group(), "order_id");
                    Reply reply = send("POST", "/api/riders/" + rider.id() + "/offers/" + field(m.group(), "offer_id") + "/accept",
                            rider.token(), null);
                    if (reply.status() == 409) continue;   // expired or taken: a correct refusal
                    expectOk(reply, "accept");
                    String other = owner.putIfAbsent(orderId, rider.id());
                    if (other != null && !other.equals(rider.id())) doubles.incrementAndGet();
                    carrying.put(orderId, System.currentTimeMillis() + 5000);
                    if (carrying.size() > CAPACITY) overloads.incrementAndGet();
                    Long ready = readyAt.get(orderId);
                    if (ready != null) waits.add(System.currentTimeMillis() - ready);
                }
                for (String orderId : List.copyOf(carrying.keySet())) {
                    if (System.currentTimeMillis() < carrying.get(orderId)) continue;
                    carrying.remove(orderId);
                    setStatus(orderId, rider.token(), "PICKED_UP");
                    setStatus(orderId, rider.token(), "DELIVERED");
                    delivered.add(orderId);
                }
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                problem(e);
                try { Thread.sleep(1000); } catch (InterruptedException stop) { return; }
            }
        }
    }

    static void problem(Exception e) {
        if (errors.incrementAndGet() <= 5) System.out.println("Error: " + e.getMessage());
    }

    static long finished() {
        return ours.stream().filter(delivered::contains).count();
    }

    public static void main(String[] args) throws Exception {
        url = args.length > 0 ? args[0] : "http://localhost:8080";
        secret = System.getenv("PAYMENT_WEBHOOK_SECRET");
        if (secret == null || secret.isBlank()) {
            System.out.println("Set PAYMENT_WEBHOOK_SECRET first");
            System.exit(1);
        }
        String users = expectOk(send("POST", "/api/eval/actors", null, "{\"riders\":" + RIDERS
                + ",\"restaurants\":10,\"customers\":20,\"near\":{\"lat\":" + LAT + ",\"lng\":" + LNG
                + "},\"rider_capacity\":" + CAPACITY + "}"), "actors").body();
        var riders = actors(users, "riders");
        var restaurants = actors(users, "restaurants");
        var customers = actors(users, "customers");

        long start = System.currentTimeMillis();
        var riderPool = Executors.newFixedThreadPool(RIDERS);
        riders.forEach(r -> riderPool.submit(() -> ride(r)));
        Thread.sleep(3000);

        var orderPool = Executors.newFixedThreadPool(10);
        for (int i = 0; i < ORDERS; i++) {
            int n = i;
            orderPool.submit(() -> placeOrder(customers.get(n % customers.size()), restaurants.get(n % restaurants.size())));
        }
        orderPool.shutdown();

        while (finished() < ORDERS && System.currentTimeMillis() - start < 300_000) {
            Thread.sleep(5000);
            System.out.println("created " + ours.size() + ", delivered " + finished() + ", errors " + errors.get());
        }
        running = false;
        riderPool.shutdownNow();

        var sorted = waits.stream().sorted().toList();
        System.out.println("\nDelivered:          " + finished() + " of " + ORDERS);
        System.out.println("Double assignments: " + doubles.get());
        System.out.println("Over capacity:      " + overloads.get());
        System.out.println("Errors:             " + errors.get());
        if (!sorted.isEmpty()) {
            System.out.println("Ready to assigned:  median " + sorted.get(sorted.size() / 2) + " ms, 95th percentile "
                    + sorted.get((int) (sorted.size() * 0.95)) + " ms");
        }
        boolean pass = finished() == ORDERS && doubles.get() == 0 && overloads.get() == 0 && errors.get() == 0;
        System.out.println(pass ? "PASS" : "FAIL");
        System.exit(pass ? 0 : 1);
    }
}
