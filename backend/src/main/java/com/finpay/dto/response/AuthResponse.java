package com.finpay.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Who is signed in. The tokens are deliberately NOT part of the body: they travel only in
 * HttpOnly cookies (see AuthCookies), out of reach of JavaScript.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
    private String userId;
    private String email;
    private String fullName;
    private String role;
    private boolean emailVerified;
}
