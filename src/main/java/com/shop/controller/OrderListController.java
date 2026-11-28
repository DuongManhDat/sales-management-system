package com.shop.controller;

import com.shop.dao.OrderDao;
import com.shop.model.Order;
import com.shop.control.PaginationControl;
import com.shop.model.common.PageResult;
import com.shop.service.SalesService;
import com.shop.util.FormatterUtil;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class OrderListController {
    private static final Logger log = LoggerFactory.getLogger(OrderListController.class);
    private static final DecimalFormat CURRENCY_FORMAT = new DecimalFormat("#,###");

    @FXML private TextField searchField;
    @FXML private DatePicker dateFilter;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<Order> orderTable;
    @FXML private TableColumn<Order, String> colCode;
    @FXML private TableColumn<Order, String> colDate;
    @FXML private TableColumn<Order, String> colDelivery;
    @FXML private TableColumn<Order, String> colCustomer;
    @FXML private TableColumn<Order, Number> colTotal;
    @FXML private TableColumn<Order, Number> colPaid;
    @FXML private TableColumn<Order, String> colStatus;
    @FXML private PaginationControl paginationControl;
    private int currentPage = 1;
    private static final int PAGE_SIZE = 15;

    private final OrderDao orderDao = new OrderDao();
    private final SalesService salesService = new SalesService();

    @FXML
    public void initialize() {
        statusFilter.setItems(FXCollections.observableArrayList("Đang xử lý", "Đã hoàn thành", "Đã hủy"));
        statusFilter.getSelectionModel().selectFirst();

        setupDatePickerConverter();

        colCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCode()));
        colDate.setCellValueFactory(d -> new SimpleStringProperty(
                FormatterUtil.formatDateToDdMmYyyy(d.getValue().getOrderDate())));
        colDelivery.setCellValueFactory(d -> {
            String date = d.getValue().getDeliveryDate();
            return new SimpleStringProperty(date != null && !date.isEmpty()
                    ? FormatterUtil.formatDateToDdMmYyyy(date) : "—");
        });
        colCustomer.setCellValueFactory(d -> {
            String name = d.getValue().getCustomerName();
            return new SimpleStringProperty(name != null && !name.isEmpty()
                    ? name : "KH#" + d.getValue().getCustomerId());
        });
        colTotal.setCellValueFactory(d -> new SimpleLongProperty(d.getValue().getTotal()));
        colPaid.setCellValueFactory(d -> new SimpleLongProperty(d.getValue().getDeposit()));

        // Format tiền tệ chia đơn vị và kết thúc bằng đ
        colTotal.setCellFactory(col -> createCurrencyCell());
        colPaid.setCellFactory(col -> createCurrencyCell());

        colStatus.setCellValueFactory(d -> new SimpleStringProperty(
                FormatterUtil.formatOrderStatus(d.getValue().getStatus())));
        colStatus.setCellFactory(com.shop.util.StatusBadge.createCellFactory());

        paginationControl.setPageSize(PAGE_SIZE);
        paginationControl.setOnPageChangeListener(page -> {
            this.currentPage = page;
            loadOrders();
        });

        searchField.textProperty().addListener((obs, old, val) -> {
            currentPage = 1;
            loadOrders();
        });
        dateFilter.valueProperty().addListener((obs, old, val) -> {
            currentPage = 1;
            loadOrders();
        });
        statusFilter.valueProperty().addListener((obs, old, val) -> {
            currentPage = 1;
            loadOrders();
        });
        loadOrders();
    }

    private void setupDatePickerConverter() {
        dateFilter.setConverter(new StringConverter<LocalDate>() {
            private final DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy");
            @Override
            public String toString(LocalDate date) {
                return date != null ? formatter.format(date) : "";
            }
            @Override
            public LocalDate fromString(String string) {
                if (string == null || string.trim().isEmpty()) return null;
                try {
                    return LocalDate.parse(string.trim(), formatter);
                } catch (Exception e) {
                    return null;
                }
            }
        });
    }

    private TableCell<Order, Number> createCurrencyCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(CURRENCY_FORMAT.format(item.longValue()) + " đ");
                }
                setStyle("-fx-alignment: CENTER;");
            }
        };
    }

    @FXML
    private void handleClearDate() {
        dateFilter.setValue(null);
    }

    @FXML
    private void loadOrders() {
        try {
            String keyword = searchField != null ? searchField.getText() : null;
            String filter = statusFilter != null ? statusFilter.getValue() : null;
            String dbStatus = "PENDING";
            if ("Đã hoàn thành".equals(filter)) {
                dbStatus = "COMPLETED";
            } else if ("Đã hủy".equals(filter)) {
                dbStatus = "CANCELLED";
            }
            String dateParam = null;
            if (dateFilter != null && dateFilter.getValue() != null) {
                dateParam = dateFilter.getValue().format(DateTimeFormatter.ISO_LOCAL_DATE);
            }
            PageResult<Order> pageResult = orderDao.findPagedOrders(keyword, dbStatus, dateParam, currentPage, PAGE_SIZE);
            orderTable.setItems(FXCollections.observableArrayList(pageResult.getItems()));
            if (paginationControl != null) {
                paginationControl.updateState(pageResult.getPageIndex(), pageResult.getPageSize(), pageResult.getTotalItems());
            }
        } catch (SQLException e) {
            log.error("Lỗi khi tải danh sách đơn đặt hàng", e);
        }
    }

    @FXML
    private void completeOrder() {
        Order selected = orderTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert("Chưa chọn đơn", "Vui lòng chọn 1 đơn để hoàn thành.");
            return;
        }
        if (!"PENDING".equals(selected.getStatus())) {
            showAlert("Không hợp lệ", "Chỉ hoàn thành đơn đang ở trạng thái 'Đang xử lý'.");
            return;
        }
        try {
            com.shop.model.Invoice inv = salesService.completeOrder(selected.getId());
            String successMsg = "Đã hoàn thành đơn " + selected.getCode() + ". Hàng đã xuất kho.";
            if (inv != null) {
                successMsg += "\nĐã tạo hóa đơn bán hàng " + inv.getCode();
            }
            showAlert("Thành công", successMsg);
            loadOrders();
        } catch (IllegalArgumentException e) {
            showAlert("Không hợp lệ", e.getMessage());
        } catch (SQLException e) {
            log.error("Lỗi hoàn thành đơn #{}", selected.getId(), e);
            showAlert("Lỗi hệ thống", "Không thể hoàn thành đơn: " + e.getMessage());
        }
    }

    @FXML
    private void cancelOrder() {
        Order selected = orderTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert("Chưa chọn đơn", "Vui lòng chọn 1 đơn để hủy.");
            return;
        }
        if (!"PENDING".equals(selected.getStatus())) {
            showAlert("Không hợp lệ", "Chỉ hủy đơn đang ở trạng thái 'Đang xử lý'.");
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Xác nhận hủy đơn");
        confirm.setHeaderText("Hủy đơn " + selected.getCode() + "?");
        confirm.setContentText("Tồn kho giữ chỗ sẽ được giải phóng. Thao tác này không thể hoàn tác.");
        confirm.showAndWait().ifPresent(btn -> {
            if (btn == ButtonType.OK) {
                try {
                    salesService.cancelOrder(selected.getId());
                    showAlert("Đã hủy", "Đã hủy đơn " + selected.getCode() + ".");
                    loadOrders();
                } catch (IllegalArgumentException e) {
                    showAlert("Không hợp lệ", e.getMessage());
                } catch (SQLException e) {
                    log.error("Lỗi hủy đơn #{}", selected.getId(), e);
                    showAlert("Lỗi hệ thống", "Không thể hủy đơn: " + e.getMessage());
                }
            }
        });
    }

    private void showAlert(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(content);
        alert.showAndWait();
    }
}
