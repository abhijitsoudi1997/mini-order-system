package com.abhijit.sterling_connector;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/sterling")
public class SterlingTestController {
	
	private final SterlingApiClient client;

	public SterlingTestController(SterlingApiClient client) {
		this.client = client;
	}
	
	@GetMapping(value = "/organizations", produces = MediaType.APPLICATION_XML_VALUE)
	public String organizations() {
		return client.invoke("getOrganizationList", "<Organization/>", null);
	}
	

}
