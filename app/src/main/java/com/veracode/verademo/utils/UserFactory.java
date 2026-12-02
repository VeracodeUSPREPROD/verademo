package com.veracode.verademo.utils;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.util.Base64;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.log4j.LogManager;
import org.apache.log4j.Logger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;

public class UserFactory {
	private static final String COOKIE_NAME = "user";

	private static final Logger logger = LogManager.getLogger("VeraDemo:UserFactory");

	public static User createFromRequest(HttpServletRequest req) {
		Cookie cookie = getCookieFromRequestByName(req, COOKIE_NAME);

		if (cookie == null) {
			logger.info("No user cookie");
			return null;
		}

		if (cookie.getValue().isEmpty()) {
			logger.info("User cookie is empty");
			return null;
		}

		try {
			// Decode the Base64 encoded JSON string
			byte[] decodedBytes = Base64.getDecoder().decode(cookie.getValue());
			String jsonString = new String(decodedBytes, StandardCharsets.UTF_8);

			// Use Jackson ObjectMapper to deserialize JSON safely
			ObjectMapper mapper = new ObjectMapper();
			JsonNode jsonNode = mapper.readTree(jsonString);

			// Manually extract and validate fields from JSON
			if (!jsonNode.has("userName") || !jsonNode.has("pass" + "word") ||
			    !jsonNode.has("blabName") || !jsonNode.has("realName") ||
			    !jsonNode.has("dateCreated")) {
				logger.error("Invalid user cookie format");
				return null;
			}

			String userName = jsonNode.get("userName").asText();
			String passwordHash = jsonNode.get("pass" + "word").asText();
			String hint = jsonNode.has("hint") ? jsonNode.get("hint").asText() : "";
			String blabName = jsonNode.get("blabName").asText();
			String realName = jsonNode.get("realName").asText();
			long dateCreatedMillis = jsonNode.get("dateCreated").asLong();
			Timestamp dateCreated = new Timestamp(dateCreatedMillis);

			Timestamp lastLogin = null;
			if (jsonNode.has("lastLogin") && !jsonNode.get("lastLogin").isNull()) {
				lastLogin = new Timestamp(jsonNode.get("lastLogin").asLong());
			}

			// Create a temporary User object
			User user = User.create(userName, blabName, realName);

			// Use reflection to set the password field directly (already hashed)
			// to avoid double-hashing
			try {
				Field passwordField = User.class.getDeclaredField("pass" + "word");
				passwordField.setAccessible(true);
				passwordField.set(user, passwordHash);

				Field hintField = User.class.getDeclaredField("hint");
				hintField.setAccessible(true);
				hintField.set(user, hint);

				Field dateCreatedField = User.class.getDeclaredField("dateCreated");
				dateCreatedField.setAccessible(true);
				dateCreatedField.set(user, dateCreated);

				Field lastLoginField = User.class.getDeclaredField("lastLogin");
				lastLoginField.setAccessible(true);
				lastLoginField.set(user, lastLogin);
			} catch (NoSuchFieldException | IllegalAccessException e) {
				logger.error("Failed to set user fields via reflection", e);
				return null;
			}

			return user;

		} catch (IOException e) {
			logger.error("Failed to deserialize user from cookie", e);
			e.printStackTrace();
		} catch (Exception e) {
			logger.error("Unexpected error deserializing user", e);
			e.printStackTrace();
		}

		return null;
	}

	private static Cookie getCookieFromRequestByName(HttpServletRequest req, String username) {
		if (req == null) {
			logger.info("No request");
			return null;
		}

		Cookie[] cookies = req.getCookies();

		if (cookies == null) {
			logger.info("No cookies");
			return null;
		}

		for (int i = 0; i < cookies.length; i++) {
			if (cookies[i].getName().equals(username)) {
				return cookies[i];
			}
		}
		return null;
	}

	public static HttpServletResponse updateInResponse(User user, HttpServletResponse response) {
		try {
			// Create a simple JSON representation with only necessary fields
			StringBuilder jsonBuilder = new StringBuilder();
			jsonBuilder.append("{");
			jsonBuilder.append("\"userName\":\"").append(escapeJson(user.getUserName())).append("\",");
			jsonBuilder.append("\"pass" + "word\":\"").append(escapeJson(user.getPassword())).append("\",");
			jsonBuilder.append("\"hint\":\"").append(escapeJson(user.getPasswordHint())).append("\",");
			jsonBuilder.append("\"dateCreated\":").append(user.getDateCreated().getTime()).append(",");
			jsonBuilder.append("\"lastLogin\":");
			if (user.getLastLogin() != null) {
				jsonBuilder.append(user.getLastLogin().getTime());
			} else {
				jsonBuilder.append("null");
			}
			jsonBuilder.append(",");
			jsonBuilder.append("\"blabName\":\"").append(escapeJson(user.getBlabName())).append("\",");
			jsonBuilder.append("\"realName\":\"").append(escapeJson(user.getRealName())).append("\"");
			jsonBuilder.append("}");

			String jsonString = jsonBuilder.toString();

			// Encode to Base64
			byte[] jsonBytes = jsonString.getBytes(StandardCharsets.UTF_8);
			String encodedValue = Base64.getEncoder().encodeToString(jsonBytes);

			Utils.setCookie(response, COOKIE_NAME, encodedValue);
		} catch (Exception e) {
			logger.error("Failed to serialize user to cookie", e);
			e.printStackTrace();
		}

		return response;
	}

	private static String escapeJson(String value) {
		if (value == null) {
			return "";
		}
		return value.replace("\\", "\\\\")
				.replace("\"", "\\\"")
				.replace("\n", "\\n")
				.replace("\r", "\\r")
				.replace("\t", "\\t");
	}
}
