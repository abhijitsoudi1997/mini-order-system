package com.abhijit.sterling_connector;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.abhijit.sterling_connector.OrderDtos.CreateOrderRequest;
import com.abhijit.sterling_connector.OrderDtos.CreateOrderResponse;

@RestController
@RequestMapping("/sterling/orders")
public class SterlingOrderController {
	
	private final SterlingOrderService orderService;

	public SterlingOrderController(SterlingOrderService orderService) {
		this.orderService = orderService;
	}
	
	@PostMapping
	public CreateOrderResponse createOrder(@RequestBody CreateOrderRequest request) {
		return orderService.createOrder(request);
	}

}
