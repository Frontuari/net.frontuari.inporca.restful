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
 * Copyright (C) 2019 INGEINT <https://www.ingeint.com> and contributors (see README.md file).
 */

package net.frontuari.ws.base;

import java.util.Properties;

import org.apache.cxf.message.Exchange;
import org.apache.cxf.message.Message;
import org.apache.cxf.phase.PhaseInterceptorChain;
import org.compiere.util.Env;
import org.compiere.util.Trx;

public class RequestEnv {

	public static final String REQUEST_TRX_NAME_KEY = "trx.name";
	public static final String REQUEST_TRX_ROLLBACK_KEY = "trx.rollback";

	public static String getCurrentTrxName() {
		Message message = PhaseInterceptorChain.getCurrentMessage();
		if (message == null || message.getExchange() == null) {
			return null;
		}
		return (String) message.getExchange().get(REQUEST_TRX_NAME_KEY);
	}

	public static Properties getCtx() {
		return Env.getCtx();
	}

	public static void markRollback() {
		markRollback(PhaseInterceptorChain.getCurrentMessage());
	}

	public static void markRollback(Message message) {
		if (message != null && message.getExchange() != null) {
			message.getExchange().put(REQUEST_TRX_ROLLBACK_KEY, Boolean.TRUE);
		}
	}

	public static boolean isRollbackMarked(Exchange exchange) {
		return exchange != null && Boolean.TRUE.equals(exchange.get(REQUEST_TRX_ROLLBACK_KEY));
	}

	public static void rollbackCurrentTrx() {
		markRollback();
		String trxName = getCurrentTrxName();
		if (trxName != null) {
			Trx trx = Trx.get(trxName, false);
			if (trx != null && trx.isActive()) {
				trx.rollback();
			}
		}
	}
}
