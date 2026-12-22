package com.abhijit.sterling_connector;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Service
public class SterlingApiClient {
	
	private final RestClient restClient = RestClient.create();
	
	@Value("${sterling.url}")
	private String url;
	
	@Value("${sterling.user-id}")
	private String userId;
	
	@Value("${sterling.password}")
	private String password;
	
	//Calls a Sterling API by name, templateXML can be null (Sterling then uses default output template)
	public String invoke(String apiName, String inputXml, String templateXml) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("YFSEnvironment.progId", "SterlingConnector");
		form.add("InteropApiName", apiName);
		form.add("ApiName", apiName);
		form.add("isFlow", "N");
		form.add("ServiceName", "");
		form.add("YFSEnvironment.userId", userId);
		form.add("YFSEnvironment.password", password);
		form.add("InteropApiData", inputXml);
		form.add("TemplateData", templateXml == null ? "" : templateXml);
		
		return restClient.post()
				.uri(url)
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(form)
				.retrieve()
				.body(String.class);
	}
	

}
