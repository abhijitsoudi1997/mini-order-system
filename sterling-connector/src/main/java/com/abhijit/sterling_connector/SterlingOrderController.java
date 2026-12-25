package com.abhijit.sterling_connector;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.abhijit.sterling_connector.OrderDtos.CancelOrderRequest;
import com.abhijit.sterling_connector.OrderDtos.ChangeQuantityRequest;
import com.abhijit.sterling_connector.OrderDtos.CreateOrderRequest;
import com.abhijit.sterling_connector.OrderDtos.CreateOrderResponse;
import com.abhijit.sterling_connector.OrderDtos.OrderDetails;
import com.abhijit.sterling_connector.OrderDtos.OrderStatusResponse;
import com.abhijit.sterling_connector.OrderDtos.OrderSummary;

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
	
    // POST /sterling/orders/via-service  -> Sterling service SC_CreateOrder_Sync
	@PostMapping("/via-service")
	public CreateOrderResponse createOrderViaService(@RequestBody CreateOrderRequest request) {
		return orderService.createOrderViaService(request);
	}
	
    // POST /sterling/orders/web  (body: <WebOrder> XML)  -> service SC_WebOrder_Create_Sync
	@PostMapping(value = "/web", consumes = "application/xml")
	public CreateOrderResponse createWebOrder(@RequestBody String webOrderXml) {
		return orderService.createWebOrder(webOrderXml);
	}
	
	// GET /sterling/orders?limit=10  -> getOrderList
	@GetMapping
	public List<OrderSummary> getOrderList(@RequestParam(defaultValue = "10") int limit){
		return orderService.getOrderList(limit);
	}
	
	// GET /sterling/orders/{orderNo}  -> getOrderDetails
	@GetMapping("/{orderNo}")
	public OrderDetails getOrderDetails(@PathVariable String orderNo) {
		return orderService.getOrderDetails(orderNo);
	}
	
	// PATCH /sterling/orders/{orderNo}/lines/{primeLineNo}  -> changeOrder (quantity)
	@PatchMapping("/{orderNo}/lines/{primeLineNo}")
	public OrderStatusResponse changeLineQuantity(@PathVariable String orderNo, @PathVariable String primeLineNo, @RequestBody 
			ChangeQuantityRequest request) {
		return orderService.changeLineQuantity(orderNo, primeLineNo, request.quantity());
	}
	
	// POST /sterling/orders/{orderNo}/cancel  -> changeOrder Action=CANCEL
	@PostMapping("/{orderNo}/cancel")
	public OrderStatusResponse cancelOrder(@PathVariable String orderNo, @RequestBody(required = false) CancelOrderRequest request) {
		String reasonCode = request != null ? request.reasonCode() : null;
		return orderService.cancelOrder(orderNo, reasonCode);
	}

}
