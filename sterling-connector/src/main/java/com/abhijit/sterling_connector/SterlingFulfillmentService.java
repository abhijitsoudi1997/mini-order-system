package com.abhijit.sterling_connector;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.abhijit.sterling_connector.FulfillmentDtos.ReleaseResponse;
import com.abhijit.sterling_connector.FulfillmentDtos.ShipmentResponse;

@Service
public class SterlingFulfillmentService {
	
	private static final Logger log = LoggerFactory.getLogger(SterlingFulfillmentService.class);
	
	private static final String ORDER_STATUS_TEMPLATE = "<Order OrderNo=\"\" Status=\"\"/>";
	
	private static final String ORDER_LINES_TEMPLATE = "<Order OrderNo=\"\" Status=\"\"><OrderLines>"
	          + "<OrderLine PrimeLineNo=\"\" SubLineNo=\"\" OrderedQty=\"\" ShipNode=\"\">"
	          + "<Item ItemID=\"\" ProductClass=\"\" UnitOfMeasure=\"\"/>"
	          + "</OrderLine></OrderLines></Order>";
	
	private static final String SHIPMENT_TEMPLATE = "<Shipment ShipmentKey=\"\" ShipmentNo=\"\" Status=\"\"/>";

	private final SterlingApiClient client;
	private final String enterpriseCode;
	private final String defaultShipNode;
	public SterlingFulfillmentService(SterlingApiClient client, 
									@Value("${sterling.order.enterprise-code}") String enterpriseCode, 
									@Value("${sterling.order.ship-node}")String defaultShipNode) {
		this.client = client;
		this.enterpriseCode = enterpriseCode;
		this.defaultShipNode = defaultShipNode;
	}
	
    /** scheduleOrder with ScheduleAndRelease, then read back the order status. */
	public ReleaseResponse releaseOrder(String orderNo) {
		Document in  = XmlUtil.newDocument("ScheduleOrder");
		Element r = in.getDocumentElement();
		r.setAttribute("OrderNo", orderNo);
		r.setAttribute("EnterpriseCode", enterpriseCode);
		r.setAttribute("DocumentType", "0001");
		r.setAttribute("ScheduleAndRelease", "Y");
		r.setAttribute("IgnoreReleaseDate", "Y");
		client.invoke("scheduleOrder", XmlUtil.toXmlString(in), "", false);
		
		String status = call("getOrderDetails", orderKeyXml(orderNo), ORDER_STATUS_TEMPLATE, true)
		        .getAttribute("Status");
		log.info("Order {} after scheduleOrder: {} ", orderNo, status);
		
		return new ReleaseResponse(orderNo, status);
	}
	
    /** Builds shipment lines from the order, then createShipment (order 3200 -> 3350). */
	public ShipmentResponse createShipment(String orderNo, int releaseNo) {
		Element order = call("getOrderDetails", orderKeyXml(orderNo), ORDER_LINES_TEMPLATE, true);
		
		NodeList lines = order.getElementsByTagName("OrderLine");
		if(lines.getLength() == 0) {
			throw new IllegalArgumentException("Order " + orderNo + " has no lines to ship");
		}
		
		Document in = XmlUtil.newDocument("Shipment");
		Element s  = in.getDocumentElement();
		s.setAttribute("DocumentType", "0001");
		s.setAttribute("EnterpriseCode", enterpriseCode);
		s.setAttribute("SellerOrganizationCode", enterpriseCode);
		s.setAttribute("ShipNode", defaultShipNode);
        // Our own ShipmentNo = idempotency: a second call for the same release fails instead of duplicating
		s.setAttribute("ShipmentNo", "SHP-" + orderNo + "-" + releaseNo);
		
		Element shipmentLines = in.createElement("ShipmentLines");
		s.appendChild(shipmentLines);
		for(int i = 0; i < lines.getLength(); i++) {
			Element ol = (Element) lines.item(i);
			Element item = (Element) ol.getElementsByTagName("Item").item(0);
			String uom = item.getAttribute("UnitOfMeasure");
			
			Element sl = in.createElement("ShipmentLine");
			sl.setAttribute("OrderNo", orderNo);
			sl.setAttribute("DocumentType", "0001");
			sl.setAttribute("PrimeLineNo", ol.getAttribute("PrimeLineNo"));
			sl.setAttribute("SubLineNo", ol.getAttribute("SubLineNo"));
			sl.setAttribute("ReleaseNo", String.valueOf(releaseNo));
			sl.setAttribute("ItemID", item.getAttribute("ItemID"));
			sl.setAttribute("ProductClass", item.getAttribute("ProductClass"));
			sl.setAttribute("UnitOfMeasure", uom.isEmpty() ? "EACH" : uom);
			sl.setAttribute("Quantity", ol.getAttribute("OrderedQty"));
			shipmentLines.appendChild(sl);
		}
		
		String shipmentKey = call("createShipment", XmlUtil.toXmlString(in), SHIPMENT_TEMPLATE, false)
		        .getAttribute("ShipmentKey");
		log.info("Created shipment {} for order {}", shipmentKey, orderNo);
		return getShipment(shipmentKey);
		
	}
	

	/** confirmShipment (shipment 1100 -> 1400, order 3350 -> 3700). */
	public ShipmentResponse confirmShipment(String shipmentKey) {
		client.invoke("confirmShipment", shipmentKeyXml(shipmentKey), SHIPMENT_TEMPLATE, false);
		log.info("Confirmed shipment {}", shipmentKey);
		return getShipment(shipmentKey);
	}
	
	public ShipmentResponse getShipment(String shipmentKey) {
		Element s = call("getShipmentDetails", shipmentKeyXml(shipmentKey), SHIPMENT_TEMPLATE, true);
		
		return new ShipmentResponse(s.getAttribute("ShipmentKey"), s.getAttribute("ShipmentNo"), s.getAttribute("Status"));
	}
	
	private Element call(String api, String xml, String template, boolean retryable) {
	    return XmlUtil.parse(client.invoke(api, xml, template, retryable)).getDocumentElement();
	}


	private String orderKeyXml(String orderNo) {
		
		Document d = XmlUtil.newDocument("Order");
		Element o = d.getDocumentElement();
		o.setAttribute("OrderNo", orderNo);
		o.setAttribute("EnterpriseCode", enterpriseCode);
		o.setAttribute("DocumentType", "0001");
		return XmlUtil.toXmlString(d);
		
	}
	
	
	private String shipmentKeyXml(String shipmentKey) {

		Document d = XmlUtil.newDocument("Shipment");
		d.getDocumentElement().setAttribute("ShipmentKey", shipmentKey);
		return XmlUtil.toXmlString(d);
	
	}

}
