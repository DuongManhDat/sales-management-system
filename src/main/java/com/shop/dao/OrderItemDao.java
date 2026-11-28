package com.shop.dao;

import com.shop.model.OrderItem;
import com.shop.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class OrderItemDao {

    public void insertAll(Connection conn, List<OrderItem> items) throws SQLException {
        String query = "INSERT INTO order_items (order_id, product_id, qty, sale_price, amount) " +
                "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            for (OrderItem item : items) {
                pstmt.setInt(1, item.getOrderId());
                pstmt.setInt(2, item.getProductId());
                pstmt.setInt(3, item.getQty());
                pstmt.setLong(4, item.getSalePrice());
                pstmt.setLong(5, item.getAmount());
                pstmt.addBatch();
            }
            pstmt.executeBatch();
        }
    }

    public List<OrderItem> findByOrderId(Connection conn, int orderId) throws SQLException {
        String query = "SELECT oi.*, p.code AS product_code, p.name AS product_name, u.name AS unit_name " +
                "FROM order_items oi " +
                "JOIN products p ON oi.product_id = p.id " +
                "LEFT JOIN units u ON p.unit_id = u.id " +
                "WHERE oi.order_id = ?";
        List<OrderItem> items = new ArrayList<>();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setInt(1, orderId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    OrderItem item = new OrderItem();
                    item.setId(rs.getInt("id"));
                    item.setOrderId(rs.getInt("order_id"));
                    item.setProductId(rs.getInt("product_id"));
                    item.setProductCode(rs.getString("product_code"));
                    item.setProductName(rs.getString("product_name"));
                    item.setUnitName(rs.getString("unit_name"));
                    item.setQty(rs.getInt("qty"));
                    item.setSalePrice(rs.getLong("sale_price"));
                    item.setAmount(rs.getLong("amount"));
                    items.add(item);
                }
            }
        }
        return items;
    }

    public List<OrderItem> findByOrderId(int orderId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return findByOrderId(conn, orderId);
        }
    }
}

