package com.abhijit.sterling_connector;

public class FulfillmentDtos {
	
	private FulfillmentDtos() {}
	
	public record ReleaseResponse(String OrderNo, String status) {}
	
	public record CreateShipmentRequest(Integer releaseNo) {}
	
	public record ShipmentResponse(String shipmentKey, String shipmentNo, String status) {}

}
