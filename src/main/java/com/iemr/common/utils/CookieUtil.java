package com.iemr.common.utils;

import java.util.Arrays;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class CookieUtil {
	
	@Value("${isProduction}")
	private Boolean isProduction;

	/**
	 * When false (default) cookies are always marked Secure, exactly as before.
	 * When true (non-production only, e.g. a LAN/camp setup over plain HTTP), the
	 * Secure flag follows the request scheme so both http and https calls work.
	 */
	@Value("${cookie.secure.auto-detect:false}")
	private boolean cookieSecureAutoDetect;

	/**
	 * Decides whether a cookie set on this request must carry the Secure flag.
	 * Production, or auto-detect off: always true (existing behaviour).
	 */
	public boolean isSecureCookie(HttpServletRequest request) {
		if (Boolean.TRUE.equals(isProduction) || !cookieSecureAutoDetect) {
			return true;
		}
		return request.isSecure()
				|| "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
	}

	public Optional<String> getCookieValue(HttpServletRequest request, String cookieName) {
		Cookie[] cookies = request.getCookies();
		if (cookies != null) {
			for (Cookie cookie : cookies) {
				if (cookieName.equals(cookie.getName())) {
					return Optional.of(cookie.getValue());
				}
			}
		}
		return Optional.empty();
	}

	public void addJwtTokenToCookie(String Jwttoken, HttpServletResponse response, HttpServletRequest request) {
	    // Create a new cookie with the JWT token
	    Cookie cookie = new Cookie("Jwttoken", Jwttoken);
	 
	    // Make the cookie HttpOnly to prevent JavaScript access for security
	    cookie.setHttpOnly(true);
	 
	    // Set the Max-Age (expiry time) in seconds (10 hours)
	    cookie.setMaxAge(60 * 60 * 10); // 10 hours expiration
	 
	    // Set the path to "/" so the cookie is available across the entire application
	    cookie.setPath("/");
	 
	    // Set the SameSite attribute for cross-site request handling (if needed)
	    // SameSite=None is only allowed together with Secure, so plain-HTTP cookies use Lax
	    boolean secure = isSecureCookie(request);
	    String sameSite;
	    if (Boolean.TRUE.equals(isProduction)) {
	    	sameSite = "Strict";
	    } else if (secure) {
	    	sameSite = "None"; // Allow cross-site cookies (can be 'Strict', 'Lax', or 'None')
	    } else {
	    	sameSite = "Lax";
	    }
	    cookie.setSecure(secure);
	 
	    // Build the Set-Cookie header manually (to add SameSite attribute support)
	    StringBuilder cookieHeader = new StringBuilder();
	    cookieHeader.append(cookie.getName()).append("=").append(cookie.getValue())
	                .append("; Path=").append(cookie.getPath())
	                .append("; Max-Age=").append(cookie.getMaxAge())
	                .append("; HttpOnly");
	 
	    // Add SameSite and Secure attributes manually if needed
	    cookieHeader.append("; SameSite=").append(sameSite);
	    if (cookie.getSecure()) {
	        cookieHeader.append("; Secure");
	    }
	 
	    // Set the custom Set-Cookie header
	    response.addHeader("Set-Cookie", cookieHeader.toString());
	}

	public static String getJwtTokenFromCookie(HttpServletRequest request) {
		if (request.getCookies() == null) {
	        return null;  // If cookies are null, return null safely.
	    }
		return Arrays.stream(request.getCookies()).filter(cookie -> "Jwttoken".equalsIgnoreCase(cookie.getName()))
				.map(Cookie::getValue).findFirst().orElse(null);
	}
}
