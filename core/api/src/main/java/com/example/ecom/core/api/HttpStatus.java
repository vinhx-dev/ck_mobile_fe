package com.example.ecom.core.api;

/**
 * Mã trạng thái HTTP mà app cần phân biệt, kèm câu thông báo mặc định cho người dùng.
 *
 *   401 UNAUTHORIZED: access token hết hạn / không hợp lệ.
 *                     AuthInterceptor đã tự refresh và gọi lại; nếu vẫn 401 nghĩa là phiên đã hết.
 *   403 FORBIDDEN   : token hợp lệ nhưng tài khoản KHÔNG CÓ QUYỀN (vd. khách gọi API admin,
 *                     tài khoản bị khoá). Không refresh, không đăng xuất.
 */
public final class HttpStatus {

    private HttpStatus() {}

    /** Không gọi được tới server, hoặc dữ liệu trả về không đọc được. */
    public static final int NETWORK_ERROR = -1;

    public static final int OK = 200;
    public static final int BAD_REQUEST = 400;
    public static final int UNAUTHORIZED = 401;
    public static final int FORBIDDEN = 403;
    public static final int NOT_FOUND = 404;

    public static boolean isSuccess(int status) {
        return status >= 200 && status < 300;
    }

    /**
     * Câu báo lỗi hiển thị cho người dùng.
     * Ưu tiên message của server; nếu server không gửi thì dùng câu mặc định theo status.
     */
    public static String message(int status, String serverMessage) {
        if (serverMessage != null && !serverMessage.trim().isEmpty()) return serverMessage;
        switch (status) {
            case UNAUTHORIZED: return "Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại";
            case FORBIDDEN:    return "Bạn không có quyền thực hiện thao tác này";
            case NOT_FOUND:    return "Không tìm thấy dữ liệu";
            case NETWORK_ERROR: return "Không thể kết nối tới máy chủ";
            default:           return "Có lỗi xảy ra (HTTP " + status + ")";
        }
    }
}
