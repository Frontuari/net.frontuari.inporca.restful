package net.frontuari.ws.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.util.Properties;
import java.util.logging.Level;

import javax.ws.rs.Consumes;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

import org.compiere.model.MDocType;
import org.compiere.model.MProduct;
import org.compiere.model.MProduction;
import org.compiere.model.MProductionLine;
import org.compiere.model.Query;
import org.compiere.util.CLogger;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.eevolution.model.MPPProductBOM;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import net.frontuari.ws.base.RequestEnv;

@Path("/mfg-orders/")
@Produces(MediaType.APPLICATION_JSON)
public class ApiInporca {

	private static final CLogger log = CLogger.getCLogger(ApiInporca.class);
	private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

	@POST
	@Path("/")
	@Consumes(MediaType.APPLICATION_JSON)
	@Produces(MediaType.APPLICATION_JSON)
	public Response app(String x) {
		if (x == null || x.isBlank()) {
			RequestEnv.markRollback();
			return buildJsonResponse("El cuerpo de la petición JSON es obligatorio.", false, Response.Status.BAD_REQUEST.getStatusCode());
		}
		try {
			JSONObject obj = new JSONObject(x);
			JSONObject batch = obj.getJSONObject("production_order");
			return registerProduction(batch);
		} catch (JSONException e) {
			RequestEnv.rollbackCurrentTrx();
			log.log(Level.WARNING, "Invalid JSON payload on POST /mfg-orders/", e);
			return buildJsonResponse("JSON inválido: " + e.getMessage(), false, Response.Status.BAD_REQUEST.getStatusCode());
		} catch (Exception e) {
			RequestEnv.rollbackCurrentTrx();
			log.log(Level.SEVERE, "Error processing POST /mfg-orders/", e);
			String msg = e.getLocalizedMessage() != null ? e.getLocalizedMessage() : e.getClass().getSimpleName();
			return buildJsonResponse(msg, false, Response.Status.INTERNAL_SERVER_ERROR.getStatusCode());
		}
	}

	private Response registerProduction(JSONObject b) {
		Properties ctx = RequestEnv.getCtx();
		String trxName = RequestEnv.getCurrentTrxName();
		int adClientId = Env.getAD_Client_ID(ctx);
		int adOrgId = Env.getAD_Org_ID(ctx);

		// Get JSON Header
		JSONObject header = b.getJSONObject("production_output");
		JSONObject product = header.getJSONObject("product");

		String documentNo = b.optString("code", "").trim();
		if (documentNo.isEmpty()) {
			RequestEnv.markRollback();
			return buildJsonResponse("El código de orden de producción (production_order.code) es obligatorio.", false, Response.Status.BAD_REQUEST.getStatusCode());
		}

		// Idempotency guard: prevent duplicate M_Production on Mango retries
		int existingProductionId = DB.getSQLValue(
				trxName,
				"SELECT M_Production_ID FROM M_Production WHERE AD_Client_ID = ? AND DocumentNo = ? AND DocStatus NOT IN ('VO','RE')",
				adClientId, documentNo);
		if (existingProductionId > 0) {
			RequestEnv.markRollback();
			return buildJsonResponse(
					"El documento de producción " + documentNo + " ya existe (M_Production_ID=" + existingProductionId + ").",
					false,
					Response.Status.CONFLICT.getStatusCode());
		}

		String finishedCode = product.optString("code", "").trim();
		String finishedName = product.optString("name", "");
		int finishedProductId = DB.getSQLValue(
				trxName,
				"SELECT M_Product_ID FROM M_Product WHERE IsActive = 'Y' AND AD_Client_ID = ? AND Value = ?",
				adClientId, finishedCode);
		if (finishedProductId <= 0) {
			RequestEnv.markRollback();
			return buildJsonResponse(
					"El producto a producir de código: " + finishedCode + " - " + finishedName + " no existe.",
					false,
					Response.Status.BAD_REQUEST.getStatusCode());
		}

		MProduct p = new MProduct(ctx, finishedProductId, trxName);
		int locatorId = p.getM_Locator_ID();
		if (locatorId <= 0) {
			RequestEnv.markRollback();
			return buildJsonResponse(
					"El producto a producir de código " + finishedCode + " no tiene un Localizador por defecto (M_Locator_ID).",
					false,
					Response.Status.BAD_REQUEST.getStatusCode());
		}

		BigDecimal outputAmount = header.getBigDecimal("amount");
		if (outputAmount == null || outputAmount.compareTo(BigDecimal.ZERO) <= 0) {
			RequestEnv.markRollback();
			return buildJsonResponse("La cantidad producida (production_output.amount) debe ser mayor que cero.", false, Response.Status.BAD_REQUEST.getStatusCode());
		}

		MPPProductBOM pbom = new Query(ctx, MPPProductBOM.Table_Name, "M_Product_ID = ? AND Value = ?", trxName)
				.setParameters(p.getM_Product_ID(), p.getValue())
				.setClient_ID()
				.setOnlyActiveRecords(true)
				.first();
		int pBOMID = pbom != null ? pbom.get_ID() : 0;

		MProduction pro = new MProduction(ctx, 0, trxName);
		int dtProductionId = MDocType.getDocType(MDocType.DOCBASETYPE_MaterialProduction);
		if (dtProductionId > 0) {
			pro.setC_DocType_ID(dtProductionId);
		}
		Timestamp now = new Timestamp(System.currentTimeMillis());
		pro.setDocumentNo(documentNo);
		pro.setAD_Org_ID(adOrgId);
		pro.setM_Product_ID(finishedProductId);
		pro.setDatePromised(now);
		pro.setMovementDate(now);
		pro.setM_Locator_ID(locatorId);
		pro.setIsCreated("Y");
		pro.setDescription("Produccion reportada desde Mango");
		if (pro.get_ColumnIndex("C_UOM_ID") >= 0) {
			pro.set_ValueOfColumn("C_UOM_ID", p.getC_UOM_ID());
		}
		if (pro.get_ColumnIndex("TrxType") >= 0) {
			pro.set_ValueOfColumn("TrxType", "P");
		}
		pro.setProductionQty(outputAmount);
		if (pBOMID > 0 && pro.get_ColumnIndex("PP_Product_BOM_ID") >= 0) {
			pro.set_ValueOfColumn("PP_Product_BOM_ID", pBOMID);
		}
		pro.saveEx(trxName);

		int productionId = pro.get_ID();

		// End product line (Line 10)
		MProductionLine proL = new MProductionLine(ctx, 0, trxName);
		proL.setM_Production_ID(productionId);
		proL.setAD_Org_ID(adOrgId);
		proL.setM_Product_ID(finishedProductId);
		proL.setDescription("");
		proL.setLine(10);
		proL.setPlannedQty(outputAmount);
		proL.setQtyUsed(outputAmount);
		proL.setMovementQty(outputAmount);
		proL.setIsEndProduct(true);
		proL.setM_Locator_ID(locatorId);
		proL.saveEx(trxName);

		// Consumption lines (Line 20, 30, ...)
		JSONArray consumptions = b.getJSONArray("consumptions");
		int lineNo = 20;
		for (int i = 0; i < consumptions.length(); i++) {
			JSONObject obj = consumptions.getJSONObject(i);
			JSONObject lProduct = obj.getJSONObject("product");
			String lineCode = lProduct.optString("code", "").trim();
			String lineName = lProduct.optString("name", "");

			int lproductId = DB.getSQLValue(
					trxName,
					"SELECT M_Product_ID FROM M_Product WHERE IsActive = 'Y' AND AD_Client_ID = ? AND Value = ?",
					adClientId, lineCode);
			if (lproductId <= 0) {
				RequestEnv.rollbackCurrentTrx();
				return buildJsonResponse(
						"El producto a consumir de código: " + lineCode + " - " + lineName + " no existe.",
						false,
						Response.Status.BAD_REQUEST.getStatusCode());
			}

			BigDecimal movementQty = obj.getBigDecimal("amount");
			if (movementQty == null || movementQty.compareTo(BigDecimal.ZERO) < 0) {
				RequestEnv.rollbackCurrentTrx();
				return buildJsonResponse(
						"Cantidad consumida inválida para el producto: " + lineCode,
						false,
						Response.Status.BAD_REQUEST.getStatusCode());
			}

			MProduct pLine = new MProduct(ctx, lproductId, trxName);
			int lineLocatorId = pLine.getM_Locator_ID() > 0 ? pLine.getM_Locator_ID() : locatorId;

			BigDecimal scrap = (pLine.get_ColumnIndex("QtyScrap") >= 0
					&& pLine.get_Value("QtyScrap") instanceof BigDecimal bd)
					? bd
					: BigDecimal.ZERO;
			BigDecimal scrapQty = BigDecimal.ZERO;
			if (scrap.compareTo(BigDecimal.ZERO) > 0) {
				scrapQty = movementQty.multiply(scrap.divide(ONE_HUNDRED, 4, RoundingMode.HALF_UP))
						.setScale(2, RoundingMode.HALF_UP);
			}
			BigDecimal totalConsumed = movementQty.add(scrapQty);

			MProductionLine proE = new MProductionLine(ctx, 0, trxName);
			proE.setDescription("Cantidad Reportada por Mango: " + movementQty
					+ ", % de Desperdicio del Producto: " + scrap
					+ ", Cantidad Desperdicio: " + scrapQty
					+ ", Total Consumido: " + totalConsumed);
			proE.setM_Production_ID(productionId);
			proE.setAD_Org_ID(adOrgId);
			proE.setM_Product_ID(lproductId);
			proE.setLine(lineNo);
			proE.setPlannedQty(movementQty);
			proE.setQtyUsed(totalConsumed);
			proE.setMovementQty(totalConsumed.negate());
			proE.setIsEndProduct(false);
			proE.setM_Locator_ID(lineLocatorId);
			if (proE.get_ColumnIndex("C_UOM_ID") >= 0) {
				proE.set_ValueOfColumn("C_UOM_ID", pLine.getC_UOM_ID());
			}
			proE.saveEx(trxName);
			lineNo += 10;
		}

		return buildJsonResponse("Guardado exitosamente", true, Response.Status.OK.getStatusCode());
	}

	private static Response buildJsonResponse(String message, boolean success, int statusCode) {
		JSONObject payload = new JSONObject();
		payload.put("success", success);
		payload.put("message", message);
		if (!success) {
			log.severe("Error API BATCH (HTTP " + statusCode + "): " + message);
		}
		return Response.status(statusCode)
				.type(MediaType.APPLICATION_JSON)
				.entity(payload.toString())
				.build();
	}
}


