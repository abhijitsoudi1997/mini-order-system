package com.abhijit.sterling_connector;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.abhijit.sterling_connector.FulfillmentDtos.CreateShipmentRequest;
import com.abhijit.sterling_connector.FulfillmentDtos.ReleaseResponse;
import com.abhijit.sterling_connector.FulfillmentDtos.ShipmentResponse;

@RestController
@RequestMapping("/sterling")
public class SterlingFulfillmentController {
	
	private final SterlingFulfillmentService service;

	public SterlingFulfillmentController(SterlingFulfillmentService service) {
		this.service = service;
	}
	
	@PostMapping("/orders/{orderNo}/release")
	public ReleaseResponse releaseOrder(@PathVariable String orderNo) {
		return service.releaseOrder(orderNo);
	}
	
	@PostMapping("/orders/{orderNo}/shipments")
	public ResponseEntity<ShipmentResponse> createShipment(@PathVariable String orderNo,
														@RequestBody(required = false) CreateShipmentRequest req){
		int releaseNo = (req == null || req.releaseNo() == null) ? 1 : req.releaseNo();
		
		return ResponseEntity.status(HttpStatus.CREATED).body(service.createShipment(orderNo, releaseNo));
	}
	
	@PostMapping("/shipments/{shipmentKey}/confirm")
	public ShipmentResponse confirmShipment(@PathVariable String shipmentKey) {
		return service.confirmShipment(shipmentKey);
	}
	
	@GetMapping("/shipments/{shipmentKey}")
	public ShipmentResponse getShipmentDetails(@PathVariable String shipmentKey) {
		return service.getShipment(shipmentKey);
	}

}
