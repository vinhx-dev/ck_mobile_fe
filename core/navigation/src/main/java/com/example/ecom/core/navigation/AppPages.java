package com.example.ecom.core.navigation;

import static com.example.ecom.core.navigation.Access.LOGIN_REQUIRED;
import static com.example.ecom.core.navigation.Access.PUBLIC;

/**
 * ===== KHAI BÁO TẤT CẢ CÁC TRANG CỦA APP (≈ <Routes> trong React Router) =====
 *
 *   React:
 *     <Route path="/product/:id"
 *            element={<ProtectedRoute><DetailLayout><ProductDetail/></DetailLayout></ProtectedRoute>} />
 *   Android:
 *     r.page(PRODUCT_DETAIL, "...ProductDetailFragment", LayoutType.DETAIL, LOGIN_REQUIRED).intArg(...)
 *
 * THÊM TRANG MỚI:
 *   1. Tạo Fragment trong module feature/<tên>:  public CartFragment() { super(R.layout.fragment_cart); }
 *   2. Thêm hằng số đường dẫn bên dưới (vd. CART = "cart")
 *   3. Thêm 1 dòng r.page(...) trong declare(): chọn LAYOUT và có CẦN ĐĂNG NHẬP không
 *   4. Thêm hàm toCart(...) trong AppRouter
 *
 * Trang được khai báo bằng TÊN CLASS (chuỗi) vì module core không được phụ thuộc vào module feature.
 * Gõ sai tên class thì app báo lỗi ngay khi mở, chỉ rõ dòng sai.
 */
public final class AppPages {

    private AppPages() {}

    // ===== ĐƯỜNG DẪN CÁC TRANG (≈ path="/product/:id") =====
    // {xxx} là tham số của đường dẫn, giống :xxx trong React.

    public static final String SPLASH = "splash";
    public static final String LOGIN = "login";
    public static final String REGISTER = "register";
    public static final String OTP = "otp?email={email}&sent={sent}";
    public static final String HOME = "home?query={query}";
    public static final String PRODUCT_LIST = "products?category={category}";
    /** Trang kết quả tìm kiếm: không có danh mục, chỉ danh sách sản phẩm khớp từ khoá. */
    public static final String SEARCH = "search?query={query}";
    /** Tìm kiếm bằng ảnh (camera / tải ảnh lên) và trang kết quả theo danh sách id. */
    public static final String IMAGE_SEARCH = "image-search";
    public static final String IMAGE_RESULTS = "image-results?ids={ids}";
    public static final String ARG_IDS = "ids";
    public static final String ORDERS = "orders";
    public static final String PROFILE = "profile";
    public static final String PURCHASE_HISTORY = "purchase-history";
    public static final String PRODUCT_DETAIL = "product/{productId}";
    public static final String VIRTUAL_TRY_ON = "virtual-try-on/{productId}";
    public static final String ORDER_DETAIL = "order/{orderId}";
    public static final String CART = "cart";
    public static final String PROFILE_EDIT = "profile-edit";
    public static final String MY_REVIEWS = "my-reviews";
    /** Chat CSKH; productId/orderId: gửi kèm thẻ sản phẩm/đơn hàng. */
    public static final String CHAT = "chat?productId={productId}&orderId={orderId}";
    /** Sổ địa chỉ và trang thêm/sửa 1 địa chỉ (addressId rỗng = thêm mới). */
    public static final String ADDRESSES = "addresses";
    public static final String ADDRESS_EDIT = "address-edit?addressId={addressId}";
    /** Trang thanh toán: từ giỏ (cartItemIds="1,2") hoặc mua ngay (productId + quantity + size). */
    public static final String CHECKOUT = "checkout?cartItemIds={cartItemIds}&productId={productId}&quantity={quantity}&size={size}";
    public static final String VERIFY_OTP = "verify_otp?email={email}";

    // Tên tham số (đọc bằng getArguments() trong Fragment)
    public static final String ARG_QUERY = "query";
    public static final String ARG_PRODUCT_ID = "productId";
    public static final String ARG_PRODUCT_NAME = "productName";
    public static final String ARG_PRODUCT_IMAGE = "productImage";
    public static final String ARG_ORDER_ID = "orderId";
    public static final String ARG_EMAIL = "email";
    public static final String ARG_CART_ITEM_IDS = "cartItemIds";
    public static final String ARG_ADDRESS_ID = "addressId";
    public static final String ARG_QUANTITY = "quantity";
    public static final String ARG_SIZE = "size";

    private static final String FEATURE = "com.example.ecom.feature.";

    static void declare(RouteTable r) {
        //     đường dẫn        trang (class Fragment)                          layout             cần đăng nhập?

        // ----- Chưa đăng nhập -----
        r.page(SPLASH,          FEATURE + "splash.SplashFragment",              LayoutType.NONE,   PUBLIC);
        r.page(LOGIN,           FEATURE + "auth.login.LoginFragment",           LayoutType.NONE,   PUBLIC);
        r.page(OTP, FEATURE + "auth.otp.OtpFragment", LayoutType.NONE, PUBLIC).stringArg("email", "").stringArg("sent", "false");
        r.page(REGISTER,        FEATURE + "auth.register.RegisterFragment",     LayoutType.NONE,   PUBLIC);
        r.page(VERIFY_OTP,      FEATURE + "auth.otp.OtpVerifyFragment",         LayoutType.NONE,   PUBLIC)
                .stringArg(ARG_EMAIL, "");

        // ----- Các tab chính -----
        r.page(HOME,            FEATURE + "home.HomeFragment",                  LayoutType.MAIN,   LOGIN_REQUIRED)
                .stringArg(ARG_QUERY, "");
        r.page(PRODUCT_LIST, FEATURE + "home.HomeFragment", LayoutType.MAIN, LOGIN_REQUIRED).stringArg("category", "");
        r.page(SEARCH,          FEATURE + "home.HomeFragment",                  LayoutType.MAIN,   LOGIN_REQUIRED)
                .stringArg(ARG_QUERY, "");
        // Camera tràn toàn màn hình, header tự vẽ đè lên camera
        r.page(IMAGE_SEARCH,    FEATURE + "product.search.ImageSearchFragment", LayoutType.NONE,   LOGIN_REQUIRED);
        r.page(IMAGE_RESULTS,   FEATURE + "home.HomeFragment",                  LayoutType.MAIN,   LOGIN_REQUIRED)
                .stringArg(ARG_IDS, "");
        r.page(ORDERS,          FEATURE + "order.list.OrdersFragment",          LayoutType.NONE,   LOGIN_REQUIRED);
        r.page(PROFILE,         FEATURE + "profile.ProfileFragment",            LayoutType.NONE,   LOGIN_REQUIRED);
        r.page(PURCHASE_HISTORY, FEATURE + "profile.history.PurchaseHistoryFragment", LayoutType.NONE, LOGIN_REQUIRED);

        // ----- Trang chi tiết -----
        r.page(PRODUCT_DETAIL,  FEATURE + "product.ProductDetailFragment",      LayoutType.DETAIL, LOGIN_REQUIRED)
                .intArg(ARG_PRODUCT_ID);
        r.page(VIRTUAL_TRY_ON, FEATURE + "product.tryon.VirtualTryOnFragment", LayoutType.NONE, LOGIN_REQUIRED)
                .intArg(ARG_PRODUCT_ID)
                .stringArg(ARG_PRODUCT_NAME, "")
                .stringArg(ARG_PRODUCT_IMAGE, "");
        r.page(ORDER_DETAIL,    FEATURE + "order.detail.OrderDetailFragment",   LayoutType.BACK,   LOGIN_REQUIRED)
                .title("Chi tiết đơn hàng")
                .intArg(ARG_ORDER_ID);
        r.page(PROFILE_EDIT,    FEATURE + "profile.edit.ProfileEditFragment",   LayoutType.BACK,   LOGIN_REQUIRED)
                .title("Sửa hồ sơ");
        r.page(MY_REVIEWS,      FEATURE + "profile.review.MyReviewsFragment",   LayoutType.BACK,   LOGIN_REQUIRED)
                .title("Sản phẩm đã đánh giá");
        r.page(CHAT,            FEATURE + "profile.chat.ChatFragment",          LayoutType.BACK,   LOGIN_REQUIRED)
                .title("CSKH")
                .stringArg(ARG_PRODUCT_ID, "")
                .stringArg(ARG_ORDER_ID, "");
        r.page(CART,            FEATURE + "order.cart.CartFragment",            LayoutType.NONE,   LOGIN_REQUIRED);
        r.page(ADDRESSES,       FEATURE + "profile.address.AddressListFragment", LayoutType.BACK,  LOGIN_REQUIRED)
                .title("Địa chỉ của tôi");
        r.page(ADDRESS_EDIT,    FEATURE + "profile.address.AddressEditFragment", LayoutType.BACK,  LOGIN_REQUIRED)
                .title("Địa chỉ giao hàng")
                .stringArg(ARG_ADDRESS_ID, "");
        r.page(CHECKOUT,        FEATURE + "order.checkout.CheckoutFragment",    LayoutType.BACK,   LOGIN_REQUIRED)
                .title("Thanh toán")
                .stringArg(ARG_CART_ITEM_IDS, "")
                .stringArg(ARG_PRODUCT_ID, "")
                .stringArg(ARG_QUANTITY, "1")
                .stringArg(ARG_SIZE, "");

        // Trang mở đầu tiên
        r.start(SPLASH);
        // Trang chuyển tới khi vào trang LOGIN_REQUIRED mà chưa đăng nhập
        r.loginPage(LOGIN);
    }
}
