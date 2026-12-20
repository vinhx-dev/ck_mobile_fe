package com.example.ecom.feature.profile.data;

import com.example.ecom.core.api.Json;

import org.json.JSONException;
import org.json.JSONObject;

/** Hồ sơ người dùng, khớp UserResponse của GET/POST /users/me. */
public class User {
    public final long id;
    public final String name;
    public final String email;
    public final String phone;
    public final String address;
    /** URL ảnh đại diện, có thể rỗng. */
    public String avatar = "";

    public User(long id, String name, String email, String phone, String address) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.address = address;
    }

    public static User fromJson(JSONObject j) throws JSONException {
        User u = new User(j.getLong("id"), Json.string(j, "fullName"), Json.string(j, "email"),
                Json.string(j, "phone"), Json.string(j, "address"));
        u.avatar = Json.string(j, "avatar");
        return u;
    }

    /** Ưu tiên hiện email, chưa có thì hiện số điện thoại. */
    public String contact() {
        return !email.isEmpty() ? email : phone;
    }
}
