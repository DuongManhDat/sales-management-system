package com.shop.controller;

import com.shop.control.PaginationControl;
import com.shop.dao.InvoiceDao;
import com.shop.dao.ReturnInvoiceDao;
import com.shop.model.Customer;
import com.shop.model.Invoice;
import com.shop.model.ReturnInvoice;
import com.shop.model.common.PageResult;
import com.shop.util.FormatterUtil;
import com.shop.util.StatusBadge;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class CustomerDetailController {

    private static final Logger log = LoggerFactory.getLogger(CustomerDetailController.class);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private Label lblCustomerName;
    @FXML private Label lblCode;
    @FXML private Label lblPhone;
    @FXML private Label lblEmail;
    @FXML private Label lblDateOfBirth;
    @FXML private Label lblGender;
    @FXML private Label lblAddress;
    @FXML private Label lblStatus;
    @FXML private Label lblNote;
    
    @FXML private Label lblTotalSales;
    @FXML private Label lblTotalDebt;

    @FXML private TabPane tabPaneCustomerHistory;

    // Invoices Tab
    @FXML private TextField txtFilterInvoiceCode;
    @FXML private DatePicker dpFilterInvoiceDate;
    @FXML private ComboBox<String> cbFilterInvoiceStatus;
    @FXML private TableView<Invoice> invoiceTable;
    @FXML private Button btnPaymentHistory;
    @FXML private TableColumn<Invoice, String> colInvoiceCode;
    @FXML private TableColumn<Invoice, String> colInvoiceDate;
    @FXML private TableColumn<Invoice, Long> colTotal;
    @FXML private TableColumn<Invoice, Long> colPaid;
    @FXML private TableColumn<Invoice, Long> colDebt;
    @FXML private TableColumn<Invoice, String> colInvoiceStatus;
    @FXML private PaginationControl paginationControl;
    private int currentInvoicePage = 1;
    private static final int INVOICE_PAGE_SIZE = 7;

    // Returns Tab
    @FXML private TextField txtFilterReturnCode;
    @FXML private TextField txtFilterReturnInvoiceCode;
    @FXML private DatePicker dpFilterReturnDate;
    @FXML private ComboBox<String> cbFilterReturnStatus;
    @FXML private TableView<ReturnInvoice> returnInvoiceTable;
    @FXML private TableColumn<ReturnInvoice, String> colReturnCode;
    @FXML private TableColumn<ReturnInvoice, String> colReturnInvoiceCode;
    @FXML private TableColumn<ReturnInvoice, String> colReturnDate;
    @FXML private TableColumn<ReturnInvoice, String> colReturnStatus;
    @FXML private PaginationControl returnPaginationControl;
    private int currentReturnPage = 1;
    private static final int RETURN_PAGE_SIZE = 7;

    private Customer currentCustomer;
    private InvoiceDao invoiceDao;
    private ReturnInvoiceDao returnInvoiceDao;
    private ObservableList<Invoice> invoiceList;
    private ObservableList<ReturnInvoice> returnInvoiceList;
    private Runnable onBackAction;
    private Runnable onEditAction;

    @FXML
    public void initialize() {
        invoiceDao = new InvoiceDao();
        returnInvoiceDao = new ReturnInvoiceDao();
        invoiceList = FXCollections.observableArrayList();
        returnInvoiceList = FXCollections.observableArrayList();
        
        setupTable();
        setupReturnTable();
        setupFilters();

        paginationControl.setPageSize(INVOICE_PAGE_SIZE);
        paginationControl.setOnPageChangeListener(page -> {
            this.currentInvoicePage = page;
            loadInvoices();
        });

        returnPaginationControl.setPageSize(RETURN_PAGE_SIZE);
        returnPaginationControl.setOnPageChangeListener(page -> {
            this.currentReturnPage = page;
            loadReturnInvoices();
        });
    }

    private void setupFilters() {
        // Cấu hình DatePicker converter cho cả 2 tab
        setupDatePicker(dpFilterInvoiceDate);
        setupDatePicker(dpFilterReturnDate);

        // Khởi tạo tùy chọn combobox trạng thái hóa đơn
        cbFilterInvoiceStatus.setItems(FXCollections.observableArrayList(
                "Tất cả", "Đã thanh toán", "Còn nợ", "Chưa thanh toán"
        ));
        cbFilterInvoiceStatus.setValue("Tất cả");

        // Khởi tạo tùy chọn combobox trạng thái trả hàng
        cbFilterReturnStatus.setItems(FXCollections.observableArrayList(
                "Tất cả", "Hoàn tất", "Đã hủy"
        ));
        cbFilterReturnStatus.setValue("Tất cả");

        // Lắng nghe sự kiện filter Tab Hóa đơn
        txtFilterInvoiceCode.textProperty().addListener((obs, oldVal, newVal) -> {
            currentInvoicePage = 1;
            loadInvoices();
        });
        dpFilterInvoiceDate.valueProperty().addListener((obs, oldVal, newVal) -> {
            currentInvoicePage = 1;
            loadInvoices();
        });
        cbFilterInvoiceStatus.valueProperty().addListener((obs, oldVal, newVal) -> {
            currentInvoicePage = 1;
            loadInvoices();
        });

        // Lắng nghe sự kiện filter Tab Trả hàng
        txtFilterReturnCode.textProperty().addListener((obs, oldVal, newVal) -> {
            currentReturnPage = 1;
            loadReturnInvoices();
        });
        txtFilterReturnInvoiceCode.textProperty().addListener((obs, oldVal, newVal) -> {
            currentReturnPage = 1;
            loadReturnInvoices();
        });
        dpFilterReturnDate.valueProperty().addListener((obs, oldVal, newVal) -> {
            currentReturnPage = 1;
            loadReturnInvoices();
        });
        cbFilterReturnStatus.valueProperty().addListener((obs, oldVal, newVal) -> {
            currentReturnPage = 1;
            loadReturnInvoices();
        });
    }

    private void setupDatePicker(DatePicker datePicker) {
        datePicker.setConverter(new StringConverter<LocalDate>() {
            @Override
            public String toString(LocalDate date) {
                return date != null ? DATE_FORMATTER.format(date) : "";
            }
            @Override
            public LocalDate fromString(String string) {
                if (string == null || string.trim().isEmpty()) return null;
                try {
                    return LocalDate.parse(string.trim(), DATE_FORMATTER);
                } catch (Exception e) {
                    return null;
                }
            }
        });
    }

    @FXML
    private void handleClearInvoiceDate() {
        dpFilterInvoiceDate.setValue(null);
    }

    @FXML
    private void handleClearReturnDate() {
        dpFilterReturnDate.setValue(null);
    }
    
    public void initData(Customer customer, Runnable onBack, Runnable onEdit) {
        this.currentCustomer = customer;
        this.onBackAction = onBack;
        this.onEditAction = onEdit;
        
        populateCustomerInfo();
        loadInvoices();
        loadReturnInvoices();
    }

    private void setupTable() {
        colInvoiceCode.setCellValueFactory(new PropertyValueFactory<>("code"));
        colInvoiceDate.setCellValueFactory(data -> new SimpleStringProperty(
                FormatterUtil.formatDateToDdMmYyyy(data.getValue().getInvoiceDate())
        ));
        colTotal.setCellValueFactory(new PropertyValueFactory<>("total"));
        colPaid.setCellValueFactory(new PropertyValueFactory<>("paid"));
        colDebt.setCellValueFactory(new PropertyValueFactory<>("debt"));

        colTotal.setCellFactory(column -> new TableCell<Invoice, Long>() {
            @Override
            protected void updateItem(Long item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format("%,d đ", item));
                }
                setStyle("-fx-alignment: CENTER-RIGHT;");
            }
        });

        colPaid.setCellFactory(column -> new TableCell<Invoice, Long>() {
            @Override
            protected void updateItem(Long item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format("%,d đ", item));
                }
                setStyle("-fx-alignment: CENTER-RIGHT;");
            }
        });

        colDebt.setCellFactory(column -> new TableCell<Invoice, Long>() {
            @Override
            protected void updateItem(Long item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.format("%,d đ", item));
                }
                setStyle("-fx-alignment: CENTER-RIGHT;");
            }
        });

        colInvoiceStatus.setCellValueFactory(data -> new SimpleStringProperty(FormatterUtil.formatInvoiceStatus(data.getValue())));
        colInvoiceStatus.setCellFactory(StatusBadge.createCellFactory());
        
        invoiceTable.setItems(invoiceList);

        // Nút Lịch sử & Thu nợ chỉ enable khi có bản ghi hóa đơn được chọn
        btnPaymentHistory.disableProperty().bind(
                invoiceTable.getSelectionModel().selectedItemProperty().isNull()
        );

        invoiceTable.setRowFactory(tv -> {
            TableRow<Invoice> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    Invoice rowData = row.getItem();
                    openInvoiceDetailDialog(rowData);
                }
            });
            return row;
        });
    }

    private void setupReturnTable() {
        colReturnCode.setCellValueFactory(new PropertyValueFactory<>("code"));
        colReturnInvoiceCode.setCellValueFactory(new PropertyValueFactory<>("invoiceCode"));
        colReturnDate.setCellValueFactory(data -> new SimpleStringProperty(
                FormatterUtil.formatDateToDdMmYyyy(data.getValue().getReturnDate())
        ));
        colReturnStatus.setCellValueFactory(data -> {
            String status = data.getValue().getStatus();
            String displayStatus = status;
            if ("COMPLETED".equalsIgnoreCase(status) || "Hoàn tất".equalsIgnoreCase(status)) {
                displayStatus = "Hoàn tất";
            } else if ("CANCELED".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status) || "Đã hủy".equalsIgnoreCase(status)) {
                displayStatus = "Đã hủy";
            }
            return new SimpleStringProperty(displayStatus);
        });

        colReturnStatus.setCellFactory(column -> new TableCell<ReturnInvoice, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label lbl = new Label(item);
                    lbl.getStyleClass().add("badge-status");
                    if ("Hoàn tất".equals(item)) {
                        lbl.getStyleClass().add("badge-status-active");
                    } else {
                        lbl.getStyleClass().add("badge-status-danger");
                    }
                    setGraphic(lbl);
                    setText(null);
                    setStyle("-fx-alignment: CENTER;");
                }
            }
        });

        returnInvoiceTable.setRowFactory(tv -> {
            TableRow<ReturnInvoice> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    ReturnInvoice rowData = row.getItem();
                    openReturnDetailDialog(rowData);
                }
            });
            return row;
        });

        returnInvoiceTable.setItems(returnInvoiceList);
    }

    private void openReturnDetailDialog(ReturnInvoice returnInvoice) {
        if (returnInvoice == null) return;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/return-detail-dialog.fxml"));
            Parent root = loader.load();

            ReturnDetailController controller = loader.getController();
            controller.setReturnInvoice(returnInvoice);

            Stage stage = new Stage();
            stage.initModality(Modality.APPLICATION_MODAL);
            if (returnInvoiceTable != null && returnInvoiceTable.getScene() != null) {
                stage.initOwner(returnInvoiceTable.getScene().getWindow());
            }
            stage.setTitle("Chi tiết Phiếu Trả Hàng - " + returnInvoice.getCode());

            javafx.geometry.Rectangle2D screenBounds = javafx.stage.Screen.getPrimary().getVisualBounds();
            double popupWidth = screenBounds.getWidth() * 0.8;
            double popupHeight = Math.min(screenBounds.getHeight() * 0.85, 750);

            Scene scene = new Scene(root, popupWidth, popupHeight);
            if (getClass().getResource("/css/app.css") != null) {
                scene.getStylesheets().add(getClass().getResource("/css/app.css").toExternalForm());
            }
            stage.setScene(scene);
            stage.showAndWait();

            if (controller.isDataChanged()) {
                loadReturnInvoices();
            }
        } catch (IOException e) {
            log.error("Lỗi khi mở dialog chi tiết phiếu trả hàng: {}", e.getMessage(), e);
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Lỗi");
            alert.setHeaderText(null);
            alert.setContentText("Không thể mở chi tiết phiếu trả hàng: " + e.getMessage());
            alert.showAndWait();
        }
    }

    @FXML
    private void handleOpenPaymentHistory() {
        Invoice selected = invoiceTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            openPaymentHistoryDialog(selected);
        }
    }

    private void openInvoiceDetailDialog(Invoice invoice) {
        if (invoice == null) return;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/invoice-detail-dialog.fxml"));
            Parent root = loader.load();
            InvoiceDetailController controller = loader.getController();
            controller.setInvoice(invoice);

            Stage stage = new Stage();
            stage.setTitle("Chi tiết hóa đơn - " + invoice.getCode());
            stage.initModality(Modality.APPLICATION_MODAL);
            if (invoiceTable.getScene() != null) {
                stage.initOwner(invoiceTable.getScene().getWindow());
            }
            stage.setScene(new Scene(root));
            stage.showAndWait();
        } catch (Exception e) {
            log.error("Lỗi khi mở chi tiết hóa đơn: {}", e.getMessage(), e);
        }
    }

    private void openPaymentHistoryDialog(Invoice invoice) {
        if (invoice == null) return;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/invoice-payment-history-dialog.fxml"));
            Parent root = loader.load();
            InvoicePaymentHistoryController controller = loader.getController();
            controller.setInvoice(invoice);

            Stage stage = new Stage();
            stage.setTitle("Lịch sử thanh toán & Thu nợ - " + invoice.getCode());
            stage.initModality(Modality.APPLICATION_MODAL);
            if (invoiceTable.getScene() != null) {
                stage.initOwner(invoiceTable.getScene().getWindow());
            }
            stage.setScene(new Scene(root));
            stage.showAndWait();

            if (controller.isPaymentRecorded()) {
                loadInvoices();
            }
        } catch (Exception e) {
            log.error("Lỗi khi mở lịch sử thanh toán: {}", e.getMessage(), e);
        }
    }

    private void populateCustomerInfo() {
        if (currentCustomer == null) return;
        
        lblCustomerName.setText(currentCustomer.getName());
        lblCode.setText(currentCustomer.getCode());
        lblPhone.setText(currentCustomer.getPhone());
        lblEmail.setText(currentCustomer.getEmail() != null ? currentCustomer.getEmail() : "-");
        if (currentCustomer.getDateOfBirth() != null) {
            lblDateOfBirth.setText(currentCustomer.getDateOfBirth().format(DATE_FORMATTER));
        } else {
            lblDateOfBirth.setText("-");
        }
        
        String genderStr = "-";
        if (currentCustomer.getGender() != null) {
            switch (currentCustomer.getGender()) {
                case MALE: genderStr = "Nam"; break;
                case FEMALE: genderStr = "Nữ"; break;
            }
        }
        lblGender.setText(genderStr);
        lblAddress.setText(currentCustomer.getAddress() != null ? currentCustomer.getAddress() : "-");
        lblNote.setText(currentCustomer.getNote() != null ? currentCustomer.getNote() : "-");
        boolean active = currentCustomer.isActive();
        lblStatus.setText(active ? "Hoạt động" : "Ngừng hoạt động");
        lblStatus.getStyleClass().removeAll("badge-status-active", "badge-status-inactive", "badge-status-danger");
        if (active) {
            lblStatus.getStyleClass().add("badge-status-active");
        } else {
            lblStatus.getStyleClass().add("badge-status-inactive");
        }
    }

    private void loadInvoices() {
        if (currentCustomer == null) return;
        String filterCode = txtFilterInvoiceCode != null ? txtFilterInvoiceCode.getText() : null;
        String filterDate = null;
        if (dpFilterInvoiceDate != null && dpFilterInvoiceDate.getValue() != null) {
            filterDate = dpFilterInvoiceDate.getValue().format(DateTimeFormatter.ISO_LOCAL_DATE);
        }
        String filterStatus = cbFilterInvoiceStatus != null ? cbFilterInvoiceStatus.getValue() : null;

        final String finalFilterCode = filterCode;
        final String finalFilterDate = filterDate;
        final String finalFilterStatus = filterStatus;

        Task<PageResult<Invoice>> loadTask = new Task<PageResult<Invoice>>() {
            @Override
            protected PageResult<Invoice> call() throws Exception {
                return invoiceDao.findPagedByCustomerId(currentCustomer.getId(), finalFilterCode, finalFilterDate, finalFilterStatus, currentInvoicePage, INVOICE_PAGE_SIZE);
            }
        };
        
        loadTask.setOnSucceeded(e -> {
            PageResult<Invoice> result = loadTask.getValue();
            invoiceList.setAll(result.getItems());
            paginationControl.updateState(result.getPageIndex(), result.getPageSize(), result.getTotalItems());
            
            // Tính tổng doanh số và nợ từ tất cả hóa đơn của khách
            try {
                List<Invoice> allInvoices = invoiceDao.findByCustomerId(currentCustomer.getId());
                long totalSales = allInvoices.stream().mapToLong(Invoice::getTotal).sum();
                long totalDebt = allInvoices.stream().mapToLong(Invoice::getDebt).sum();
                lblTotalSales.setText(String.format("%,d đ", totalSales));
                lblTotalDebt.setText(String.format("%,d đ", totalDebt));
            } catch (SQLException ex) {
                log.error("Lỗi tính tổng hóa đơn: {}", ex.getMessage(), ex);
            }
        });
        
        loadTask.setOnFailed(e -> {
            log.error("Lỗi khi tải danh sách hóa đơn: {}", e.getSource().getException().getMessage(), e.getSource().getException());
        });
        
        new Thread(loadTask).start();
    }

    private void loadReturnInvoices() {
        if (currentCustomer == null) return;
        String filterReturnCode = txtFilterReturnCode != null ? txtFilterReturnCode.getText() : null;
        String filterInvoiceCode = txtFilterReturnInvoiceCode != null ? txtFilterReturnInvoiceCode.getText() : null;
        String filterDate = null;
        if (dpFilterReturnDate != null && dpFilterReturnDate.getValue() != null) {
            filterDate = dpFilterReturnDate.getValue().format(DateTimeFormatter.ISO_LOCAL_DATE);
        }
        String filterStatus = cbFilterReturnStatus != null ? cbFilterReturnStatus.getValue() : null;

        final String finalReturnCode = filterReturnCode;
        final String finalInvoiceCode = filterInvoiceCode;
        final String finalDate = filterDate;
        final String finalStatus = filterStatus;

        Task<PageResult<ReturnInvoice>> loadTask = new Task<PageResult<ReturnInvoice>>() {
            @Override
            protected PageResult<ReturnInvoice> call() throws Exception {
                return returnInvoiceDao.findPagedByCustomerId(
                        currentCustomer.getId(), finalReturnCode, finalInvoiceCode, finalDate, finalStatus, currentReturnPage, RETURN_PAGE_SIZE
                );
            }
        };

        loadTask.setOnSucceeded(e -> {
            PageResult<ReturnInvoice> result = loadTask.getValue();
            returnInvoiceList.setAll(result.getItems());
            returnPaginationControl.updateState(result.getPageIndex(), result.getPageSize(), result.getTotalItems());
        });

        loadTask.setOnFailed(e -> {
            log.error("Lỗi khi tải danh sách phiếu trả hàng: {}", e.getSource().getException().getMessage(), e.getSource().getException());
        });

        new Thread(loadTask).start();
    }

    @FXML
    private void handleBack() {
        if (onBackAction != null) onBackAction.run();
    }

    @FXML
    private void handleEdit() {
        if (onEditAction != null) onEditAction.run();
    }
}
