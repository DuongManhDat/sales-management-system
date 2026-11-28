package com.shop.dao;

import com.shop.model.Order;
import com.shop.model.common.PageResult;
import com.shop.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class OrderDao {

    public void insert(Connection conn, Order order) throws SQLException {
        String query = "INSERT INTO orders (code, customer_id, order_date, delivery_date, subtotal, discount_pct, discount_amt, total, deposit, status, note) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement pstmt = conn.prepareStatement(query, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, order.getCode());
            pstmt.setInt(2, order.getCustomerId());
            pstmt.setString(3, order.getOrderDate());
            pstmt.setString(4, order.getDeliveryDate());
            pstmt.setLong(5, order.getSubtotal());
            pstmt.setDouble(6, order.getDiscountPct());
            pstmt.setLong(7, order.getDiscountAmt());
            pstmt.setLong(8, order.getTotal());
            pstmt.setLong(9, order.getDeposit());
            pstmt.setString(10, order.getStatus() != null ? order.getStatus() : "PENDING");
            pstmt.setString(11, order.getNote());

            pstmt.executeUpdate();

            try (ResultSet rs = pstmt.getGeneratedKeys()) {
                if (rs.next()) {
                    order.setId(rs.getInt(1));
                }
            }
        }
    }

    public Order findById(Connection conn, int id) throws SQLException {
        String query = "SELECT o.*, c.name AS customer_name FROM orders o " +
                "LEFT JOIN customers c ON o.customer_id = c.id WHERE o.id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setInt(1, id);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public Order findById(int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return findById(conn, id);
        }
    }

    public Order findByCode(Connection conn, String code) throws SQLException {
        String query = "SELECT o.*, c.name AS customer_name FROM orders o " +
                "LEFT JOIN customers c ON o.customer_id = c.id WHERE o.code = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, code);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public void updateStatus(Connection conn, int orderId, String newStatus) throws SQLException {
        String query = "UPDATE orders SET status = ? WHERE id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, newStatus);
            pstmt.setInt(2, orderId);
            pstmt.executeUpdate();
        }
    }

    public PageResult<Order> findPagedOrders(String keyword, String status, String dateFilter, int page, int pageSize) throws SQLException {
        StringBuilder sql = new StringBuilder(
                " FROM orders o LEFT JOIN customers c ON o.customer_id = c.id WHERE 1=1"
        );
        List<Object> params = new ArrayList<>();

        if (keyword != null && !keyword.trim().isEmpty()) {
            String pattern = "%" + keyword.trim() + "%";
            sql.append(" AND (o.code LIKE ? OR c.name LIKE ?)");
            params.add(pattern);
            params.add(pattern);
        }

        if (status != null && !status.trim().isEmpty() && !"ALL".equalsIgnoreCase(status) && !"Tất cả".equalsIgnoreCase(status)) {
            sql.append(" AND o.status = ?");
            params.add(status);
        }

        if (dateFilter != null && !dateFilter.trim().isEmpty()) {
            sql.append(" AND date(o.order_date) = date(?)");
            params.add(dateFilter.trim());
        }

        String countSql = "SELECT COUNT(*)" + sql.toString();
        int totalItems = 0;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(countSql)) {
            for (int idx = 0; idx < params.size(); idx++) {
                pstmt.setObject(idx + 1, params.get(idx));
            }
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    totalItems = rs.getInt(1);
                }
            }
        }

        List<Order> orders = new ArrayList<>();
        int offset = (Math.max(1, page) - 1) * pageSize;
        String querySql = "SELECT o.*, c.name AS customer_name" + sql.toString() +
                " ORDER BY o.id DESC LIMIT ? OFFSET ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(querySql)) {
            int idx = 1;
            for (Object param : params) {
                pstmt.setObject(idx++, param);
            }
            pstmt.setInt(idx++, pageSize);
            pstmt.setInt(idx, offset);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    orders.add(mapRow(rs));
                }
            }
        }

        return new PageResult<>(orders, page, pageSize, totalItems);
    }

    private Order mapRow(ResultSet rs) throws SQLException {
        Order o = new Order();
        o.setId(rs.getInt("id"));
        o.setCode(rs.getString("code"));
        o.setCustomerId(rs.getInt("customer_id"));
        o.setCustomerName(rs.getString("customer_name"));
        o.setOrderDate(rs.getString("order_date"));
        o.setDeliveryDate(rs.getString("delivery_date"));
        o.setSubtotal(rs.getLong("subtotal"));
        o.setDiscountPct(rs.getDouble("discount_pct"));
        o.setDiscountAmt(rs.getLong("discount_amt"));
        o.setTotal(rs.getLong("total"));
        o.setDeposit(rs.getLong("deposit"));
        o.setStatus(rs.getString("status"));
        o.setNote(rs.getString("note"));
        o.setCreatedAt(rs.getString("created_at"));
        return o;
    }
}
