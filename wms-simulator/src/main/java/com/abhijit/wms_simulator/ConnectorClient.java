package com.abhijit.wms_simulator;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class ConnectorClient {
	public record ReleaseResponse(String orderNo, String status) {}
	
	public record ShipmentResponse(String shipmentKey, String shipmentNo, String status) {}
	
	private final RestClient restClient;
	
	public ConnectorClient(@Value("${connector.base-url}") String baseUrl) {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		
		factory.setConnectTimeout(5_000);
		factory.setReadTimeout(60_000);
		this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
	}
	
	public ReleaseResponse releaseOrder(String orderNo) {
		return restClient.post().uri("/sterling/orders/{orderNo}/release", orderNo)
					.retrieve().body(ReleaseResponse.class);
	}
	
	public ShipmentResponse createShipment(String orderNo) {
		return restClient.post().uri("/sterling/orders/{orderNo}/shipments", orderNo)
					.contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("releaseNo", 1))
					.retrieve().body(ShipmentResponse.class);
	}
	
	public ShipmentResponse confirmShipment(String shipmentKey) {
		return restClient.post().uri("/sterling/shipments/{key}/confirm", shipmentKey)
				.retrieve().body(ShipmentResponse.class);
	}
}
