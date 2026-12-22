package com.abhijit.sterling_connector;

import java.util.List;

public class OrderDtos {

	// ---------- Day 2: create ----------

	public record Address(String firstName, String lastName, String company, String addressLine1, String city,
			String state, String zipCode, String country, String dayPhone, String email) {
	}

	public record OrderLineRequest(String itemId, String itemDesc, String productClass, String uom, double quantity) {
	}

	public record CreateOrderRequest(String orderName, // optional
			String customerPoNo, // optional
			Address shipTo, Address billTo, List<OrderLineRequest> lines) {
	}

	public record CreateOrderResponse(String orderNo, String orderHeaderKey, String status) {
	}

	
	
	// ---------- Day 3: read / change / cancel ----------

	public record OrderLineDetails(String primeLineNo, String itemId, String itemDesc, String orderedQty,
			String status) {
	}

	public record OrderDetails(String orderNo, String orderHeaderKey, String orderDate, String status,
			List<OrderLineDetails> lines) {
	}

	public record OrderSummary(String orderNo, String orderDate, String status) {
	}

	public record ChangeQuantityRequest(double quantity) {
	}

	public record CancelOrderRequest(String reasonCode) {
	} // optional body
	
	public record OrderStatusResponse(String orderNo, String status) {		
	}

}
