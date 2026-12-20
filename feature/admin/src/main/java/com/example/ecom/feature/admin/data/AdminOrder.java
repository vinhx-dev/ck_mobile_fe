package com.example.ecom.feature.admin.data;
import org.json.*;
import java.math.BigDecimal;
import java.util.*;

public final class AdminOrder {
    public long id, customerId, createdAt;
    public String status, userName, userEmail, userPhone, userAddress, note, paymentMethod, paymentStatus;
    /** Tọa độ ghim giao hàng; null nếu khách không chọn trên bản đồ. */
    public Double latitude, longitude;
    private BigDecimal total;
    public final List<AdminOrderLine> items = new ArrayList<>();
    public BigDecimal total() { return total; }
    /** Đơn VNPAY chưa trả tiền thì chưa được giao (backend cũng chặn). */
    public boolean awaitingPayment() { return "VNPAY".equals(paymentMethod) && !"PAID".equals(paymentStatus); }
    public String paymentText() {
        String method = "VNPAY".equals(paymentMethod) ? "VNPAY" : "COD (thu tiền khi giao)";
        String state = "PAID".equals(paymentStatus) ? "Đã thanh toán" : "FAILED".equals(paymentStatus) ? "Thanh toán lỗi" : "Chưa thanh toán";
        return "Thanh toán: " + method + " - " + state;
    }
    public boolean canCancel() { return "PENDING".equals(status); }
    public String nextStatus() {
        if ("PENDING".equals(status) && !awaitingPayment()) return "SHIPPING";
        return null;
    }
    public static AdminOrder fromJson(JSONObject j) throws JSONException {
        AdminOrder o = new AdminOrder();
        o.id = j.getLong("id"); o.customerId = j.getLong("userId");
        o.createdAt = AdminJson.date(j, "createdAt"); o.status = j.getString("status");
        o.userName = AdminJson.text(j, "userFullName"); o.userEmail = AdminJson.text(j, "userEmail");
        o.userPhone = AdminJson.text(j, "userPhone"); o.userAddress = AdminJson.text(j, "userAddress");
        o.note = AdminJson.text(j, "note");
        o.latitude = j.isNull("shippingLatitude") ? null : j.optDouble("shippingLatitude");
        o.longitude = j.isNull("shippingLongitude") ? null : j.optDouble("shippingLongitude");
        o.paymentMethod = j.optString("paymentMethod", "COD"); o.paymentStatus = j.optString("paymentStatus", "UNPAID");
        o.total = new BigDecimal(j.get("totalPrice").toString());
        AdminOrderLine line = new AdminOrderLine();
        line.name = j.getString("name"); line.image = AdminJson.text(j, "image");
        line.size = AdminJson.text(j, "size"); line.price = new BigDecimal(j.get("unitPrice").toString());
        line.quantity = j.getInt("quantity"); o.items.add(line);
        return o;
    }
}
