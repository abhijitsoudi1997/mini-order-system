package com.abhijit.sterling_connector;

public class SterlingUnavailableException extends RuntimeException{
	
	private final String apiName;
	private final boolean timeout;
	public SterlingUnavailableException(String apiName, String message, boolean timeout, Throwable cause) {
		super(message, cause);
		this.apiName = apiName;
		this.timeout = timeout;
	}
	public String getApiName() {
		return apiName;
	}
	public boolean isTimeout() {
		return timeout;
	}
	
	
	
}
