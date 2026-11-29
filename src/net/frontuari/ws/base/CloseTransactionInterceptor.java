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

import java.util.logging.Level;

import javax.ws.rs.core.Response;

import org.adempiere.util.ServerContext;
import org.apache.cxf.interceptor.Fault;
import org.apache.cxf.message.Exchange;
import org.apache.cxf.message.Message;
import org.apache.cxf.phase.AbstractPhaseInterceptor;
import org.apache.cxf.phase.Phase;
import org.compiere.util.CLogger;
import org.compiere.util.Trx;

public class CloseTransactionInterceptor extends AbstractPhaseInterceptor<Message> {

	private static final CLogger log = CLogger.getCLogger(CloseTransactionInterceptor.class);

	public CloseTransactionInterceptor() {
		super(Phase.POST_LOGICAL);
	}

	@Override
	public void handleMessage(Message message) throws Fault {
		try {
			Exchange exchange = message != null ? message.getExchange() : null;
			String trxName = exchange != null
					? (String) exchange.get(RequestEnv.REQUEST_TRX_NAME_KEY)
					: RequestEnv.getCurrentTrxName();

			if (trxName != null) {
				Trx trx = Trx.get(trxName, false);
				if (trx != null) {
					try {
						boolean shouldRollback = RequestEnv.isRollbackMarked(exchange)
								|| hasFaultOrErrorStatus(message, exchange);
						if (shouldRollback) {
							trx.rollback();
						} else if (trx.isActive()) {
							trx.commit();
						}
					} catch (Exception e) {
						log.log(Level.SEVERE, "Error finalizing REST transaction " + trxName, e);
						trx.rollback();
					} finally {
						trx.close();
					}
				}
			}
		} finally {
			// Always release ThreadLocal ServerContext before returning worker thread to Jetty pool
			ServerContext.dispose();
		}
	}

	private static boolean hasFaultOrErrorStatus(Message message, Exchange exchange) {
		if (message != null) {
			if (message.getContent(Exception.class) != null) {
				return true;
			}
			Object statusObj = message.get(Message.RESPONSE_CODE);
			if (statusObj instanceof Integer status && status >= 400) {
				return true;
			}
		}
		if (exchange != null) {
			Response jaxrsResp = exchange.get(Response.class);
			if (jaxrsResp != null && jaxrsResp.getStatus() >= 400) {
				return true;
			}
		}
		return false;
	}
}
