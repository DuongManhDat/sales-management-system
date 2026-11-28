-- V10: Đồng bộ các khoản đã thanh toán tại quầy vào bảng payments để sổ nợ dòng tiền đầy đủ
INSERT INTO payments (invoice_id, amount, payment_date, note, status, payment_type)
SELECT i.id,
       MIN(i.paid, i.total) AS amount,
       i.invoice_date AS payment_date,
       ('Thanh toán tại quầy HĐ ' || i.code) AS note,
       'ACTIVE' AS status,
       'POS_PAYMENT' AS payment_type
FROM invoices i
WHERE i.paid > 0
  AND NOT EXISTS (
      SELECT 1 FROM payments p WHERE p.invoice_id = i.id
  );

