package com.abhijit.sterling_connector;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@Service
public class SterlingApiClient {
	
    private static final Logger log = LoggerFactory.getLogger(SterlingApiClient.class);

	
	private final RestClient restClient;

	private String url;	
	
	private String userId;
	
	private String password;
	
	private final int maxRetries;
	
	
	
	public SterlingApiClient(@Value("${sterling.url}") String url, @Value("${sterling.user-id}") String userId,
								@Value("${sterling.password}") String password, @Value("${sterling.connect-timeout-ms:5000}") long connectTimeoutsMs, 
								@Value("${sterling.read-timeout-ms:30000}") long readTimeoutMs, @Value("${sterling.max-retries:2}") int maxRetries) {

		this.url = url;
		this.userId = userId;
		this.password = password;
		this.maxRetries = maxRetries;
		
		// Timeouts: never wait forever for Sterling
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofMillis(connectTimeoutsMs));	// time to open the connection
		factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));			// time to wait for the response
		this.restClient = RestClient.builder().requestFactory(factory).build();
		
	}
	
    // Default: no retry (safe for APIs that change data)
	public String invoke(String apiName, String inputXml, String templateXml) {
		return invoke(apiName, inputXml, templateXml, false);
	}

    // retryable=true only for read APIs (getOrderDetails, getOrderList, ...)
	public String invoke(String apiName, String inputXml, String templateXml, boolean retryable) {
		int maxAttempts = retryable ? maxRetries + 1 : 1;
		
		for(int attempt = 1 ; ; attempt++) {
			try {
				return callOnce(apiName, inputXml, templateXml, false);
			} catch(ResourceAccessException e) {
				boolean timeout = e.getCause() instanceof SocketTimeoutException;
				if(attempt >= maxAttempts) {
					throw new SterlingUnavailableException(apiName, "Sterling " + apiName + (timeout ? " timed out" : " not reachable") 
							+ " after " + attempt + " attempt(s)", timeout, e);
				}
				log.warn("Sterling {} attempt {} failed ({}), retrying...", apiName, attempt, e.getMessage());
				sleep(1000L * attempt);
			}
		}
	}
	
    // Calls a Sterling SERVICE (IsFlow=Y). Services change data, so no retry.
    public String invokeService(String serviceName, String inputXml) {
        try {
            return callOnce(serviceName, inputXml, null, true);
        } catch (ResourceAccessException e) {
            boolean timeout = e.getCause() instanceof SocketTimeoutException;
            throw new SterlingUnavailableException(serviceName,
                    "Sterling service " + serviceName + (timeout ? " timed out" : " not reachable"),
                    timeout, e);
        }
    }

	//Calls a Sterling API by name, templateXML can be null (Sterling then uses default output template)
	public String callOnce(String apiName, String inputXml, String templateXml, boolean isFlow) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("YFSEnvironment.progId", "SterlingConnector");
		form.add("InteropApiName", apiName);
        form.add("ApiName", isFlow ? "" : apiName);
        form.add("IsFlow", isFlow ? "Y" : "N");
        form.add("ServiceName", isFlow ? apiName : "");
		form.add("YFSEnvironment.userId", userId);
		form.add("YFSEnvironment.password", password);
		form.add("InteropApiData", inputXml);
		form.add("TemplateData", templateXml == null ? "" : templateXml);
		
		log.debug("Sterling {} input: {}", apiName, inputXml);
		long start = System.currentTimeMillis();
		
        // exchange(): read the body ourselves, whatever the HTTP status is
		HttpResult result = restClient.post()
				.uri(url)
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(form)
				.exchange((request, response) -> new HttpResult(
														response.getStatusCode().value(), 
														new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8)));
		
		long took = System.currentTimeMillis() - start;
		String body = result.body() == null ? "" : result.body().trim();
		
        // HTML instead of XML: usually a login/authentication problem on the Sterling side
        String lower = body.toLowerCase();
        if (lower.startsWith("<!doctype") || lower.startsWith("<html")) {
            log.warn("Sterling {} returned HTML (HTTP {}). First 300 chars: {}",
                    apiName, result.status(), body.substring(0, Math.min(300, body.length())));
            throw new SterlingUnavailableException(apiName,
                    "Sterling returned an HTML page instead of XML (HTTP " + result.status()
                            + ") - check the Sterling user ID/password", false, null);
        }
		
        // Not XML at all (e.g. HTML error page, empty body) -> treat as unavailable
		if(!body.startsWith("<")) {
			throw new SterlingUnavailableException(apiName, "Unexpected response from Sterling (HTTP " + result.status() + ")", false, null);
		}
		
		Element root;
		
		try {
			root = XmlUtil.parse(body).getDocumentElement();
		} catch(IllegalStateException e) {
			throw new SterlingUnavailableException(apiName, "Sterling response is not valid XML (HTTP " + result.status() + ")", false, e);
		}
		
		if("Errors".equals(root.getNodeName())) {
			SterlingApiException error = toApiException(apiName, root);
			log.warn("Sterling {} returned error {} in {} ms: {}", apiName, error.getErrorCode(), took, error.getErrorDescription());
			throw error;
		}
		
		log.info("Sterling {} OK in {} ms", apiName, took);
		log.debug("Sterling {} output: {}", apiName, body);
		
		return body;
	}
	
	// Takes the first <Error> that has a description
	private SterlingApiException toApiException(String apiName, Element errorsRoot) {
		NodeList errors = errorsRoot.getElementsByTagName("Error");
		for(int i = 0; i < errors.getLength(); i++) {
			Element error = (Element) errors.item(i);
			String description = error.getAttribute("ErrorDescription");
			if(!description.isBlank()) {
				return new SterlingApiException(apiName, error.getAttribute("ErrorCode"), description);
			}
		}
		
		return new SterlingApiException(apiName, "UNKNOWN", "Sterling returned an error without description");
	}
	
	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private record HttpResult(int status, String body) {};
	
}
