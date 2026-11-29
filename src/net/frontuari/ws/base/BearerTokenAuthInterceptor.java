/**
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 * Copyright (C) 2026 Frontuari, C.A. <https://frontuari.net> and contributors.
 */
package net.frontuari.ws.base;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;

import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

import org.apache.cxf.interceptor.Fault;
import org.apache.cxf.message.Message;
import org.apache.cxf.phase.AbstractPhaseInterceptor;
import org.apache.cxf.phase.Phase;
import org.compiere.model.MSysConfig;
import org.compiere.util.CLogger;
import org.compiere.util.Env;
import org.json.JSONObject;

/**
 * Optional Bearer Token / API Key authentication interceptor for Inporca REST endpoints.
 * <p>
 * Leaves {@code GET /version} accessible as a health-check endpoint. For all other endpoints,
 * checks {@code MSysConfig} key {@code INPORCA_REST_API_TOKEN}:
 * <ul>
 *   <li>If configured (non-blank): requires matching {@code Authorization: Bearer <token>} or
 *       {@code X-API-Key: <token>} using constant-time comparison; otherwise aborts with HTTP 401.</li>
 *   <li>If unset/blank: permits requests temporarily over internal network/VPN until Mango sends
 *       the authentication header.</li>
 * </ul>
 */
public class BearerTokenAuthInterceptor extends AbstractPhaseInterceptor<Message> {

	public static final String SYSCONFIG_API_TOKEN = "INPORCA_REST_API_TOKEN";

	private static final CLogger log = CLogger.getCLogger(BearerTokenAuthInterceptor.class);

	public BearerTokenAuthInterceptor() {
		super(Phase.PRE_INVOKE);
	}

	@Override
	public void handleMessage(Message message) throws Fault {
		if (isPublicHealthCheck(message)) {
			return;
		}

		Properties ctx = RequestEnv.getCtx();
		int adClientId = Env.getAD_Client_ID(ctx);
		int adOrgId = Env.getAD_Org_ID(ctx);

		String expectedToken = MSysConfig.getValue(SYSCONFIG_API_TOKEN, null, adClientId, adOrgId);
		if (expectedToken == null || expectedToken.isBlank()) {
			if (log.isLoggable(Level.FINE)) {
				log.fine("INPORCA_REST_API_TOKEN is not configured; allowing internal network request.");
			}
			return;
		}

		String providedToken = extractToken(message);
		if (!constantTimeEquals(providedToken, expectedToken.trim())) {
			log.warning("Rejected unauthorized REST request to " + message.get(Message.REQUEST_URI));
			RequestEnv.markRollback(message);

			JSONObject body = new JSONObject();
			body.put("success", false);
			body.put("message", "Unauthorized");

			Response unauthorized = Response.status(Response.Status.UNAUTHORIZED)
					.type(MediaType.APPLICATION_JSON)
					.entity(body.toString())
					.build();
			message.getExchange().put(Response.class, unauthorized);
			message.getInterceptorChain().abort();
		}
	}

	private static boolean isPublicHealthCheck(Message message) {
		String httpMethod = (String) message.get(Message.HTTP_REQUEST_METHOD);
		String requestUri = (String) message.get(Message.REQUEST_URI);
		if (!"GET".equalsIgnoreCase(httpMethod) || requestUri == null) {
			return false;
		}
		String trimmed = requestUri.endsWith("/") && requestUri.length() > 1
				? requestUri.substring(0, requestUri.length() - 1)
				: requestUri;
		return trimmed.endsWith("/version");
	}

	@SuppressWarnings("unchecked")
	private static String extractToken(Message message) {
		Object headersObj = message.get(Message.PROTOCOL_HEADERS);
		if (!(headersObj instanceof Map<?, ?> rawMap)) {
			return null;
		}
		Map<String, List<String>> headers = (Map<String, List<String>>) rawMap;
		for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
			String headerName = entry.getKey();
			List<String> values = entry.getValue();
			if (headerName == null || values == null || values.isEmpty()) {
				continue;
			}
			if ("Authorization".equalsIgnoreCase(headerName)) {
				String auth = values.get(0);
				if (auth != null && auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
					return auth.substring(7).trim();
				}
			} else if ("X-API-Key".equalsIgnoreCase(headerName)) {
				String apiKey = values.get(0);
				if (apiKey != null && !apiKey.isBlank()) {
					return apiKey.trim();
				}
			}
		}
		return null;
	}

	static boolean constantTimeEquals(String provided, String expected) {
		if (provided == null || expected == null) {
			return false;
		}
		byte[] a = provided.getBytes(StandardCharsets.UTF_8);
		byte[] b = expected.getBytes(StandardCharsets.UTF_8);
		return MessageDigest.isEqual(a, b);
	}
}
