package com.abhijit.sterling_connector;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import com.abhijit.sterling_connector.OrderDtos.Address;
import com.abhijit.sterling_connector.OrderDtos.CreateOrderRequest;
import com.abhijit.sterling_connector.OrderDtos.CreateOrderResponse;
import com.abhijit.sterling_connector.OrderDtos.OrderLineRequest;

@Service
public class SterlingOrderService {
	
	private static final String CREATE_ORDER_TEMPLATE =  "<Order OrderHeaderKey=\"\" OrderNo=\"\" Status=\"\"/>";
	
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
