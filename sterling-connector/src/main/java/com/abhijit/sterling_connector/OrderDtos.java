package com.abhijit.sterling_connector;

import java.util.List;

public class OrderDtos {
	
	public record Address(String firstName, String lastName, String company,
            String addressLine1, String city, String state,
            String zipCode, String country, String dayPhone, String email) {}
	
	public record OrderLineRequest(String itemId, String itemDesc, String productClass,
            String uom, double quantity) {}

public record CreateOrderRequest(String orderName,      // optional
              String customerPoNo,   					// optional
              Address shipTo,
              Address billTo,
              List<OrderLineRequest> lines) {}

public record CreateOrderResponse(String orderNo, String orderHeaderKey, String status) {}

}
