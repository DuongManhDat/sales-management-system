package com.shop.controller;

import com.shop.dao.CustomerDao;
import com.shop.dao.InvoiceDao;
import com.shop.dao.InvoiceItemDao;
import com.shop.dao.ReturnInvoiceItemDao;
import com.shop.model.Customer;
import com.shop.model.Invoice;
import com.shop.model.InvoiceItem;
import com.shop.util.FormatterUtil;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class InvoiceDetailController {
    private static final Logger log = LoggerFactory.getLogger(InvoiceDetailController.class);
    private static final DecimalFormat CURRENCY_FORMAT = new DecimalFormat("#,###");

    @FXML private Label lblCode;
    @FXML private Label lblDate;
    @FXML private Label lblCustomer;
    @FXML private Label lblPhone;
    @FXML private Label lblStatus;

    @FXML private TableView<InvoiceItem> tableItems;
    @FXML private TableColumn<InvoiceItem, Number> colIndex;
    @FXML private TableColumn<InvoiceItem, String> colProductCode;
    @FXML private TableColumn<InvoiceItem, String> colProductName;
    @FXML private TableColumn<InvoiceItem, String> colUnitName;
    @FXML private TableColumn<InvoiceItem, Integer> colQty;
    @FXML private TableColumn<InvoiceItem, Integer> colReturnedQty;
    @FXML private TableColumn<InvoiceItem, Integer> colNetQty;
    @FXML private TableColumn<InvoiceItem, Long> colSalePrice;
    @FXML private TableColumn<InvoiceItem, Long> colAmount;

    @FXML private Label lblSubtotal;
    @FXML private Label lblDiscount;
    @FXML private Label lblTotal;
    @FXML private Label lblPaid;
    @FXML private Label lblDebt;

    @FXML private Button btnPaymentHistory;

    private final InvoiceItemDao invoiceItemDao = new InvoiceItemDao();
    private final ReturnInvoiceItemDao returnInvoiceItemDao = new ReturnInvoiceItemDao();
    private final CustomerDao customerDao = new CustomerDao();
    private final InvoiceDao invoiceDao = new InvoiceDao();
    private final Map<Integer, Integer> alreadyReturnedMap = new HashMap<>();

    private Invoice currentInvoice;
    private boolean dataChanged = false;

    @FXML
    public void initialize() {
        setupTable();
    }

    private void setupTable() {
        colIndex.setCellValueFactory(column -> new ReadOnlyObjectWrapper<>(tableItems.getItems().indexOf(column.getValue()) + 1));
        
        colProductCode.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getProductCode() != null && !data.getValue().getProductCode().trim().isEmpty()
                        ? data.getValue().getProductCode()
                        : "SP#" + data.getValue().getProductId()
        ));
        
        colProductName.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getProductName() != null && !data.getValue().getProductName().trim().isEmpty()
                        ? data.getValue().getProductName()
                        : "Sản phẩm #" + data.getValue().getProductId()
        ));
        
        colUnitName.setCellValueFactory(data -> new SimpleStringProperty(
                data.getValue().getUnitName() != null && !data.getValue().getUnitName().trim().isEmpty()
                        ? data.getValue().getUnitName()
                        : "—"
        ));
        
        colQty.setCellValueFactory(new PropertyValueFactory<>("qty"));

        colReturnedQty.setCellValueFactory(data -> {
            int returned = alreadyReturnedMap.getOrDefault(data.getValue().getId(), 0);
            return new javafx.beans.property.SimpleObjectProperty<>(returned);
        });
        colReturnedQty.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item == 0) {
                    setText("-");
                    setStyle("-fx-alignment: CENTER; -fx-text-fill: #9CA3AF;");
                } else {
                    setText(String.valueOf(item));
                    setStyle("-fx-alignment: CENTER; -fx-text-fill: #DC2626; -fx-font-weight: bold;");
                }
            }
        });

        colNetQty.setCellValueFactory(data -> {
            int returned = alreadyReturnedMap.getOrDefault(data.getValue().getId(), 0);
            int net = Math.max(0, data.getValue().getQty() - returned);
            return new javafx.beans.property.SimpleObjectProperty<>(net);
        });
        colNetQty.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Integer item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(String.valueOf(item));
                    setStyle("-fx-alignment: CENTER; -fx-text-fill: #047857; -fx-font-weight: bold;");
                }
            }
        });

        colSalePrice.setCellValueFactory(new PropertyValueFactory<>("salePrice"));
        colSalePrice.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Long item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(CURRENCY_FORMAT.format(item) + " đ");
                }
                setStyle("-fx-alignment: CENTER_RIGHT;");
            }
        });

        colAmount.setCellValueFactory(new PropertyValueFactory<>("amount"));
        colAmount.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Long item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(CURRENCY_FORMAT.format(item) + " đ");
                }
                setStyle("-fx-alignment: CENTER_RIGHT; -fx-font-weight: bold;");
            }
        });
    }

    public void setInvoice(Invoice invoice) {
        this.currentInvoice = invoice;
        refreshInvoiceDisplay();
    }

    public boolean isDataChanged() {
        return dataChanged;
    }

    private void refreshInvoiceDisplay() {
        if (currentInvoice == null) return;

        lblCode.setText(currentInvoice.getCode());
        lblDate.setText(FormatterUtil.formatDateToDdMmYyyy(currentInvoice.getInvoiceDate()));

        // Thông tin khách hàng
        String customerName = currentInvoice.getCustomerName();
        if (customerName == null || customerName.trim().isEmpty()) {
            customerName = "KH #" + currentInvoice.getCustomerId();
        }
        lblCustomer.setText(customerName);

        try {
            Customer c = customerDao.findById(currentInvoice.getCustomerId());
            if (c != null && c.getPhone() != null && !c.getPhone().trim().isEmpty()) {
                lblPhone.setText(c.getPhone());
            } else {
                lblPhone.setText("—");
            }
        } catch (SQLException e) {
            log.warn("Không thể tìm số điện thoại của khách hàng ID={}: {}", currentInvoice.getCustomerId(), e.getMessage());
            lblPhone.setText("—");
        }

        // Trạng thái hóa đơn
        String statusText = FormatterUtil.formatInvoiceStatus(currentInvoice);
        lblStatus.setText(statusText);
        if ("Đã thanh toán".equalsIgnoreCase(statusText)) {
            lblStatus.setStyle("-fx-background-color: #DEF7EC; -fx-text-fill: #03543F; -fx-padding: 4 12; -fx-background-radius: 4; -fx-font-weight: bold;");
        } else if ("Đã hủy".equalsIgnoreCase(statusText)) {
            lblStatus.setStyle("-fx-background-color: #F3F4F6; -fx-text-fill: #4B5563; -fx-padding: 4 12; -fx-background-radius: 4; -fx-font-weight: bold;");
        } else {
            lblStatus.setStyle("-fx-background-color: #FDE8E8; -fx-text-fill: #9B1C1C; -fx-padding: 4 12; -fx-background-radius: 4; -fx-font-weight: bold;");
        }

        // Tóm tắt tài chính
        lblSubtotal.setText(CURRENCY_FORMAT.format(currentInvoice.getSubtotal()) + " đ");
        lblDiscount.setText(CURRENCY_FORMAT.format(currentInvoice.getDiscountAmt()) + " đ");
        lblTotal.setText(CURRENCY_FORMAT.format(currentInvoice.getTotal()) + " đ");
        lblPaid.setText(CURRENCY_FORMAT.format(currentInvoice.getPaid()) + " đ");
        lblDebt.setText(CURRENCY_FORMAT.format(currentInvoice.getDebt()) + " đ");

        // Tải danh sách chi tiết các mặt hàng
        loadInvoiceItems(currentInvoice.getId());
    }

    private void loadInvoiceItems(int invoiceId) {
        try {
            alreadyReturnedMap.clear();
            Map<Integer, Integer> retMap = returnInvoiceItemDao.getReturnedQtyMapByInvoiceId(invoiceId);
            alreadyReturnedMap.putAll(retMap);

            List<InvoiceItem> items = invoiceItemDao.findByInvoiceId(invoiceId);
            tableItems.setItems(FXCollections.observableArrayList(items));
        } catch (SQLException e) {
            log.error("Lỗi khi tải chi tiết các mặt hàng của hóa đơn ID={}: {}", invoiceId, e.getMessage(), e);
        }
    }

    @FXML
    private void handleOpenPaymentHistory() {
        if (currentInvoice == null) return;
        try {
            Stage currentStage = (Stage) lblCode.getScene().getWindow();
            javafx.stage.Window ownerWindow = currentStage != null ? currentStage.getOwner() : null;

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/invoice-payment-history-dialog.fxml"));
            Parent root = loader.load();
            InvoicePaymentHistoryController controller = loader.getController();
            controller.setInvoice(currentInvoice);

            Stage stage = new Stage();
            stage.setTitle("Lịch sử thanh toán & Thu nợ - " + currentInvoice.getCode());
            stage.initModality(Modality.APPLICATION_MODAL);
            if (ownerWindow != null) {
                stage.initOwner(ownerWindow);
            }
            stage.setScene(new Scene(root));

            // Đóng popup chi tiết hóa đơn hiện tại để chỉ có 1 popup hiển thị tại một thời điểm
            if (currentStage != null) {
                currentStage.close();
            }

            stage.show();
            stage.setOnHidden(ev -> {
                if (controller.isPaymentRecorded()) {
                    this.dataChanged = true;
                }
            });
        } catch (Exception e) {
            log.error("Lỗi khi mở lịch sử thanh toán từ chi tiết hóa đơn: {}", e.getMessage(), e);
        }
    }

    @FXML
    private void handleClose() {
        Stage stage = (Stage) lblCode.getScene().getWindow();
        if (stage != null) {
            stage.close();
        }
    }
}
