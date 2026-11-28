-- V11: Tách riêng bảng orders (Đơn đặt hàng) và invoices (Hóa đơn bán hàng)

-- 1. Tạo bảng orders
CREATE TABLE IF NOT EXISTS orders (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    code          TEXT    NOT NULL UNIQUE,
    customer_id   INTEGER NOT NULL REFERENCES customers(id),
    order_date    TEXT    NOT NULL,
    delivery_date TEXT,
    subtotal      INTEGER NOT NULL DEFAULT 0,
    discount_pct  REAL    NOT NULL DEFAULT 0,
    discount_amt  INTEGER NOT NULL DEFAULT 0,
    total         INTEGER NOT NULL DEFAULT 0,
    deposit       INTEGER NOT NULL DEFAULT 0,
    status        TEXT    NOT NULL DEFAULT 'PENDING',
    note          TEXT,
    created_at    TEXT    DEFAULT (datetime('now', 'localtime'))
);

-- 2. Tạo bảng order_items
CREATE TABLE IF NOT EXISTS order_items (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    order_id   INTEGER NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id INTEGER NOT NULL REFERENCES products(id),
    qty        INTEGER NOT NULL,
    sale_price INTEGER NOT NULL,
    amount     INTEGER NOT NULL
);

-- 3. Tạo index cho orders và order_items
CREATE INDEX IF NOT EXISTS idx_orders_customer_id ON orders(customer_id);
CREATE INDEX IF NOT EXISTS idx_orders_status ON orders(status);
CREATE INDEX IF NOT EXISTS idx_orders_order_date ON orders(order_date);
CREATE INDEX IF NOT EXISTS idx_order_items_order_id ON order_items(order_id);

-- 4. Tạo bảng payments tạm thời để cho phép invoice_id NULL (đối với tiền cọc đơn hàng)
CREATE TABLE IF NOT EXISTS payments_new (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    invoice_id    INTEGER REFERENCES invoices(id),
    order_id      INTEGER REFERENCES orders(id),
    amount        INTEGER NOT NULL,
    payment_date  TEXT    NOT NULL,
    note          TEXT,
    status        TEXT    DEFAULT 'ACTIVE',
    cancelled_at  TEXT,
    cancel_reason TEXT,
    payment_type  TEXT    DEFAULT 'PAYMENT'
);

INSERT OR IGNORE INTO payments_new (id, invoice_id, amount, payment_date, note, status, cancelled_at, cancel_reason, payment_type)
SELECT id, invoice_id, amount, payment_date, note, status, cancelled_at, cancel_reason, payment_type FROM payments;

DROP TABLE payments;
ALTER TABLE payments_new RENAME TO payments;

ALTER TABLE invoices ADD COLUMN order_id INTEGER REFERENCES orders(id);

-- 5. Đồng bộ các đơn đặt hàng cũ từ invoices sang orders
INSERT OR IGNORE INTO orders (code, customer_id, order_date, delivery_date, subtotal, discount_pct, discount_amt, total, deposit, status, note, created_at)
SELECT code, customer_id, invoice_date, delivery_date, subtotal, discount_pct, discount_amt, total, paid,
       CASE 
           WHEN status = 'CANCELLED' THEN 'CANCELLED'
           WHEN status = 'PENDING' THEN 'PENDING'
           ELSE 'COMPLETED'
       END,
       'Đơn đặt hàng cũ chuyển đổi từ hóa đơn',
       invoice_date
FROM invoices
WHERE code LIKE 'DH%';

-- 6. Đồng bộ chi tiết sản phẩm cũ sang order_items
INSERT OR IGNORE INTO order_items (order_id, product_id, qty, sale_price, amount)
SELECT o.id, ii.product_id, ii.qty, ii.sale_price, ii.amount
FROM invoice_items ii
JOIN invoices i ON ii.invoice_id = i.id
JOIN orders o ON o.code = i.code
WHERE i.code LIKE 'DH%';

-- 7. Cập nhật liên kết order_id trong invoices cho các đơn đã sinh hóa đơn
UPDATE invoices
SET order_id = (SELECT id FROM orders WHERE orders.code = invoices.code)
WHERE code LIKE 'DH%' AND (status != 'PENDING' OR status IS NULL);

-- 8. Cập nhật chuẩn hóa trạng thái thanh toán trong invoices:
UPDATE invoices
SET status = 'PAID'
WHERE status = 'COMPLETED' AND debt <= 0;

UPDATE invoices
SET status = 'PARTIAL'
WHERE status = 'COMPLETED' AND debt > 0;

UPDATE invoices
SET status = 'PAID'
WHERE status IN ('Đã thanh toán', 'DA THANH TOAN');

UPDATE invoices
SET status = 'PARTIAL'
WHERE status IN ('Còn nợ', 'CON NO', 'UNPAID');

-- 9. Xóa các đơn đặt hàng còn đang PENDING khỏi bảng invoices
DELETE FROM invoice_items
WHERE invoice_id IN (SELECT id FROM invoices WHERE status = 'PENDING' AND code LIKE 'DH%');

DELETE FROM invoices
WHERE status = 'PENDING' AND code LIKE 'DH%';
