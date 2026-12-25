package com.abhijit.sterling_connector;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import com.abhijit.sterling_connector.OrderDtos.Address;
import com.abhijit.sterling_connector.OrderDtos.CreateOrderRequest;
import com.abhijit.sterling_connector.OrderDtos.CreateOrderResponse;
import com.abhijit.sterling_connector.OrderDtos.OrderDetails;
import com.abhijit.sterling_connector.OrderDtos.OrderLineDetails;
import com.abhijit.sterling_connector.OrderDtos.OrderLineRequest;
import com.abhijit.sterling_connector.OrderDtos.OrderStatusResponse;
import com.abhijit.sterling_connector.OrderDtos.OrderSummary;

@Service
public class SterlingOrderService {
	
	
	// ---------- Output templates: only these attributes come back ----------
	
	private static final String CREATE_ORDER_TEMPLATE =  "<Order OrderHeaderKey=\"\" OrderNo=\"\" Status=\"\"/>";
	
	private static final String ORDER_DETAILS_TEMPLATE =
            "<Order OrderHeaderKey=\"\" OrderNo=\"\" OrderDate=\"\" Status=\"\">"
          + "<OrderLines><OrderLine PrimeLineNo=\"\" SubLineNo=\"\" OrderedQty=\"\" Status=\"\">"
          + "<Item ItemID=\"\" ItemDesc=\"\"/>"
          + "</OrderLine></OrderLines></Order>";

    private static final String ORDER_LIST_TEMPLATE =
            "<OrderList><Order OrderNo=\"\" OrderDate=\"\" Status=\"\"/></OrderList>";

    private static final String ORDER_STATUS_TEMPLATE =
            "<Order OrderNo=\"\" Status=\"\"/>";
	
	private final SterlingApiClient client;
	
	@Value("${sterling.order.enterprise-code}")
	private String enterpriseCode;
	
	@Value("${sterling.order.ship-node}")
	private String shipNode;
	
	@Value("${sterling.order.line-type}")
	private String lineType;

	public SterlingOrderService(SterlingApiClient client) {
		this.client = client;
	}
	
	// =====================================================================
    // Day 2: createOrder
    // =====================================================================
	
	public CreateOrderResponse createOrder(CreateOrderRequest request) {
		String inputXml = buildCreateOrderXml(request);
		String outputXml = client.invoke("createOrder", inputXml, CREATE_ORDER_TEMPLATE);
		
		Element root = XmlUtil.parse(outputXml).getDocumentElement();
		if(!"Order".equals(root.getNodeName())) {
			// Sterling returned <Errors> instead of <Order>. Proper handling comes on Day 4.
			throw new IllegalStateException("Sterling createOrder failed: " + outputXml);
		}
		
		return new CreateOrderResponse(
				root.getAttribute("OrderNo"),
				root.getAttribute("OrderHeaderKey"),
				root.getAttribute("Status"));
	}
	
    // Day 5: createOrder through our Sterling service SC_CreateOrder_Sync
	public CreateOrderResponse createOrderViaService(CreateOrderRequest request) {
		String inputXml = buildMinimalOrderXml(request);
		String outputXml = client.invokeService("SC_CreateOrder_Sync", inputXml);
		
		Element order = XmlUtil.parse(outputXml).getDocumentElement();
		
		if(!"Order".equals(order.getNodeName())) {
			throw new IllegalStateException("Service returned <" + order.getNodeName() + "> instead of <Order>");
		}
		
		return new CreateOrderResponse(
				order.getAttribute("OrderNo"),
				order.getAttribute("OrderHeaderKey"),
				order.getAttribute("Status"));
	}
	
    // Day 6: the website sends its own <WebOrder> XML; Sterling's service maps and validates it
	public CreateOrderResponse createWebOrder(String webOrderXml) {
        // Reject non-XML or wrong root before calling Sterling -> 400
		Element root;
		
		try {
			root = XmlUtil.parse(webOrderXml).getDocumentElement();
		} catch(IllegalStateException e) {
			throw new IllegalArgumentException("Body is not well-formed XML");
		}
		
		if(!"WebOrder".equals(root.getNodeName())) {
			throw new IllegalArgumentException("Root element must be <WebOrder>, got <" + root.getNodeName() + ">");
		}
		
		String outputXml = client.invokeService("SC_WebOrder_Create_Sync", webOrderXml);
		Element order = XmlUtil.parse(outputXml).getDocumentElement();
		if(!"Order".equals(order.getNodeName())) {
			throw new IllegalStateException("Service returned <" + order.getNodeName() + "> instead of <Order>");
		}
		
		return new CreateOrderResponse(
				order.getAttribute("OrderNo"),
				order.getAttribute("OrderHeaderKey"),
				order.getAttribute("Status"));
		
	}
	
	// =====================================================================
    // Day 3: getOrderDetails
    // =====================================================================
	
	public OrderDetails getOrderDetails(String orderNo) {
		Element order = callAndExpect("getOrderDetails", orderKeyXml(orderNo), ORDER_DETAILS_TEMPLATE, "Order", true);
		
		List<OrderLineDetails> lines = new ArrayList<>();
		NodeList lineNodes = order.getElementsByTagName("OrderLine");
		
		for(int i = 0; i < lineNodes.getLength(); i++) {
			Element line = (Element) lineNodes.item(i);
			Element item = (Element) line.getElementsByTagName("Item").item(0);
			lines.add(new OrderLineDetails(
					line.getAttribute("PrimeLineNo"),
					item != null ? item.getAttribute("ItemID") : "",
					item != null ? item.getAttribute("ItemDesc") : "",
					line.getAttribute("OrderedQty"),
					line.getAttribute("Status")));
		}
		
		return new OrderDetails(
				order.getAttribute("OrderNo"),
				order.getAttribute("OrderHeaderKey"),
				order.getAttribute("OrderDate"),
				order.getAttribute("Status"),
				lines);
	}
	
	
	// =====================================================================
    // Day 3: getOrderList (latest orders first)
    // =====================================================================
	
	public List<OrderSummary> getOrderList(int limit){
		Document doc = XmlUtil.newDocument("Order");
		Element input = doc.getDocumentElement();
		input.setAttribute("EnterpriseCode", enterpriseCode);
		input.setAttribute("DocumentType", "0001");
		input.setAttribute("MaximumRecords", String.valueOf(limit));
		
		Element orderBy = doc.createElement("OrderBy");
		Element attribute = doc.createElement("Attribute");
		attribute.setAttribute("Name", "OrderDate");
		attribute.setAttribute("Desc", "Y");
		orderBy.appendChild(attribute);
		input.appendChild(orderBy);
		
		Element orderList = callAndExpect("getOrderList", XmlUtil.toXmlString(doc), ORDER_LIST_TEMPLATE, "OrderList", true);
		
		List<OrderSummary> result = new ArrayList<>();
		NodeList orders = orderList.getElementsByTagName("Order");
		for(int i=0; i < orders.getLength(); i++) {
			Element o = (Element) orders.item(i);
			result.add(new OrderSummary(
					o.getAttribute("OrderNo"),
					o.getAttribute("OrderDate"),
					o.getAttribute("Status")));
		}
		
		return result;
	}
	
	// =====================================================================
    // Day 3: changeOrder - change one line's quantity
    // =====================================================================
	
	public OrderStatusResponse changeLineQuantity(String orderNo, String primeLineNo, double quantity) {
		Document doc = XmlUtil.parse(orderKeyXml(orderNo));
		Element order = doc.getDocumentElement();
		
		Element orderLines = doc.createElement("OrderLines");
		Element orderLine = doc.createElement("OrderLine");
		orderLine.setAttribute("PrimeLineNo", primeLineNo);
		orderLine.setAttribute("SubLineNo", "1");
		orderLine.setAttribute("OrderedQty", String.valueOf(quantity));
		orderLine.setAttribute("Action", "MODIFY");
		orderLines.appendChild(orderLine);
		order.appendChild(orderLines);
		
		Element result = callAndExpect("changeOrder", XmlUtil.toXmlString(doc), ORDER_STATUS_TEMPLATE, "Order", false);
		
		return new OrderStatusResponse(result.getAttribute("OrderNo"), result.getAttribute("Status"));
	}
	
	// =====================================================================
    // Day 3: changeOrder with Action=CANCEL - cancel the whole order
    // =====================================================================
	
	public OrderStatusResponse cancelOrder(String orderNo, String reasonCode) {
		Document doc = XmlUtil.parse(orderKeyXml(orderNo));
		Element order = doc.getDocumentElement();
		order.setAttribute("Action", "CANCEL");
		if(reasonCode != null && !reasonCode.isBlank()) {
			order.setAttribute("ModificationReasonCode", reasonCode);
		}

		Element result = callAndExpect("changeOrder", XmlUtil.toXmlString(doc), ORDER_STATUS_TEMPLATE, "Order", false);
		return new OrderStatusResponse(result.getAttribute("OrderNo"), result.getAttribute("Status"));
	}
	
	 // =====================================================================
     // Helpers
     // =====================================================================
	
	// The three attributes that identify an order: OrderNo + EnterpriseCode + DocumentType
    private String orderKeyXml(String orderNo) {
        Document doc = XmlUtil.newDocument("Order");
        Element order = doc.getDocumentElement();
        order.setAttribute("OrderNo", orderNo);
        order.setAttribute("EnterpriseCode", enterpriseCode);
        order.setAttribute("DocumentType", "0001");
        return XmlUtil.toXmlString(doc);
    }
	
   // Calls Sterling and checks the root element. If Sterling sent <Errors>, throw.
    private Element callAndExpect(String apiName, String inputXml, String template, String expectedRoot, boolean retryable) {
        String outputXml = client.invoke(apiName, inputXml, template, retryable);
        Element root = XmlUtil.parse(outputXml).getDocumentElement();
        if (!expectedRoot.equals(root.getNodeName())) {
            // Proper error handling comes on Day 4
            throw new IllegalStateException("Sterling " + apiName + " returned <"
                    + root.getNodeName() + "> instead of <" + expectedRoot + ">");
        }
        return root;
    }
    
	private String buildCreateOrderXml(CreateOrderRequest request) {
		// Unique values if the caller didn't send them
        String suffix = String.valueOf(System.currentTimeMillis());
        String orderName = isBlank(request.orderName()) ? "WebOrder-" + suffix : request.orderName();
        String customerPoNo = isBlank(request.customerPoNo()) ? "PO-" + suffix : request.customerPoNo();
        
        Document doc = XmlUtil.newDocument("Order");
        Element order = doc.getDocumentElement();
        order.setAttribute("PaymentStatus", "NOT_APPLICABLE");
        order.setAttribute("EnterpriseCode", enterpriseCode);
        order.setAttribute("SellerOrganizationCode", enterpriseCode);
        order.setAttribute("ShipNode", shipNode);
        order.setAttribute("DocumentType", "0001");   // 0001 = Sales Order
        order.setAttribute("OrderName", orderName);
        order.setAttribute("CustomerPONo", customerPoNo);
        
        order.appendChild(personInfo(doc, "PersonInfoShipTo", request.shipTo()));
        // Bill-to falls back to ship-to if not sent
        Address billTo = request.billTo() != null ? request.billTo() : request.shipTo();
        order.appendChild(personInfo(doc, "PersonInfoBillTo", billTo));
        
        Element orderLines = doc.createElement("OrderLines");
        int primeLineNo = 1;
        for (OrderLineRequest line : request.lines()) {
            Element orderLine = doc.createElement("OrderLine");
            orderLine.setAttribute("LineType", lineType);
            orderLine.setAttribute("OrderedQty", String.valueOf(line.quantity()));
            orderLine.setAttribute("ShipNode", shipNode);
            orderLine.setAttribute("PrimeLineNo", String.valueOf(primeLineNo++));

            Element item = doc.createElement("Item");
            item.setAttribute("ItemID", line.itemId());
            item.setAttribute("ItemDesc", line.itemDesc());
            item.setAttribute("ProductClass", line.productClass());
            orderLine.appendChild(item);

            Element tranQty = doc.createElement("OrderLineTranQuantity");
            tranQty.setAttribute("TransactionalUOM", line.uom());
            orderLine.appendChild(tranQty);

            orderLines.appendChild(orderLine);
        }
        order.appendChild(orderLines);

        return XmlUtil.toXmlString(doc);
	}
	
    // Day 5: minimal order XML - the service's XSL adds EnterpriseCode, ShipNode, LineType, etc.
    private String buildMinimalOrderXml(CreateOrderRequest request) {
        String suffix = String.valueOf(System.currentTimeMillis());
        String orderName = isBlank(request.orderName()) ? "WebOrder-" + suffix : request.orderName();
        String customerPoNo = isBlank(request.customerPoNo()) ? "PO-" + suffix : request.customerPoNo();

        Document doc = XmlUtil.newDocument("Order");
        Element order = doc.getDocumentElement();
        order.setAttribute("OrderName", orderName);
        order.setAttribute("CustomerPONo", customerPoNo);

        order.appendChild(personInfo(doc, "PersonInfoShipTo", request.shipTo()));
        Address billTo = request.billTo() != null ? request.billTo() : request.shipTo();
        order.appendChild(personInfo(doc, "PersonInfoBillTo", billTo));

        Element orderLines = doc.createElement("OrderLines");
        int primeLineNo = 1;
        for (OrderLineRequest line : request.lines()) {
            Element orderLine = doc.createElement("OrderLine");
            orderLine.setAttribute("PrimeLineNo", String.valueOf(primeLineNo++));
            orderLine.setAttribute("OrderedQty", String.valueOf(line.quantity()));

            Element item = doc.createElement("Item");
            item.setAttribute("ItemID", line.itemId());
            item.setAttribute("ItemDesc", line.itemDesc());
            item.setAttribute("ProductClass", line.productClass());
            orderLine.appendChild(item);

            Element tranQty = doc.createElement("OrderLineTranQuantity");
            tranQty.setAttribute("TransactionalUOM", line.uom());
            orderLine.appendChild(tranQty);

            orderLines.appendChild(orderLine);
        }
        order.appendChild(orderLines);
        return XmlUtil.toXmlString(doc);
    }
	
	private Element personInfo(Document doc, String elementName, Address a) {
        Element person = doc.createElement(elementName);
        person.setAttribute("FirstName", a.firstName());
        person.setAttribute("LastName", a.lastName());
        person.setAttribute("Company", nullToEmpty(a.company()));
        person.setAttribute("AddressLine1", a.addressLine1());
        person.setAttribute("City", a.city());
        person.setAttribute("State", a.state());
        person.setAttribute("ZipCode", a.zipCode());
        person.setAttribute("Country", a.country());
        person.setAttribute("DayPhone", nullToEmpty(a.dayPhone()));
        person.setAttribute("EMailID", nullToEmpty(a.email()));
        return person;
    }
	
	private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
	

}
