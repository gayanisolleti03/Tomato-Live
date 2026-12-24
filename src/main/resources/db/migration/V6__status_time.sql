-- When the order entered its current status, so delays can be measured per stage.
ALTER TABLE orders ADD COLUMN status_changed_at TIMESTAMPTZ NOT NULL DEFAULT now();
UPDATE orders SET status_changed_at = created_at;

CREATE FUNCTION touch_status_changed_at() RETURNS trigger AS $$
BEGIN
    NEW.status_changed_at := now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER orders_status_changed BEFORE UPDATE OF status ON orders
    FOR EACH ROW EXECUTE FUNCTION touch_status_changed_at();
