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

import org.adempiere.util.ServerContext;
import org.apache.cxf.interceptor.Fault;
import org.apache.cxf.message.Message;
import org.apache.cxf.phase.AbstractPhaseInterceptor;
import org.apache.cxf.phase.Phase;
import org.compiere.model.MSysConfig;
import org.compiere.util.Env;

public class ConfigContextInterceptor extends AbstractPhaseInterceptor<Message> {

	public static final String SYSCONFIG_CLIENT_ID = "INPORCA_REST_CLIENT_ID";
	public static final String SYSCONFIG_ORG_ID = "INPORCA_REST_ORG_ID";
	public static final String SYSCONFIG_LANGUAGE = "INPORCA_REST_LANGUAGE";
	public static final String SYSCONFIG_USER_ID = "INPORCA_REST_USER_ID";

	private static final int DEFAULT_CLIENT_ID = 1000000;
	private static final int DEFAULT_ORG_ID = 1000001;
	private static final String DEFAULT_LANGUAGE = "es_CO";

	public ConfigContextInterceptor() {
		super(Phase.PRE_LOGICAL);
	}

	@Override
	public void handleMessage(Message message) throws Fault {
		int adClientId = MSysConfig.getIntValue(SYSCONFIG_CLIENT_ID, DEFAULT_CLIENT_ID, 0);
		int adOrgId = MSysConfig.getIntValue(SYSCONFIG_ORG_ID, DEFAULT_ORG_ID, adClientId);
		String language = MSysConfig.getValue(SYSCONFIG_LANGUAGE, DEFAULT_LANGUAGE, adClientId, adOrgId);
		int adUserId = MSysConfig.getIntValue(SYSCONFIG_USER_ID, 0, adClientId, adOrgId);

		Properties ctx = new Properties();
		ctx.put("#AD_Client_ID", String.valueOf(adClientId));
		ctx.put("#AD_Org_ID", String.valueOf(adOrgId));
		ctx.put("#AD_Language", (language != null && !language.isBlank()) ? language.trim() : DEFAULT_LANGUAGE);
		if (adUserId > 0) {
			ctx.put("#AD_User_ID", String.valueOf(adUserId));
		}
		ServerContext.setCurrentInstance(ctx);
		Env.setCtx(ctx);
	}
}
