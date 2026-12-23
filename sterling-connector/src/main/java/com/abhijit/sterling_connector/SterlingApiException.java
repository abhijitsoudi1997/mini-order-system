package com.abhijit.sterling_connector;

//Sterling processed the call and returned <Errors> (e.g. invalid order, invalid item)
public class SterlingApiException extends RuntimeException{
	
	private final String apiName;
	private final String errorCode;
	private final String errorDescription;
	
	public SterlingApiException(String apiName, String errorCode, String errorDescription) {
		super("Sterling " + apiName + " failed: " + errorCode + " - " + errorDescription);
		this.apiName = apiName;
		this.errorCode = errorCode;
		this.errorDescription = errorDescription;
	}

	public String getApiName() {
		return apiName;
	}

	public String getErrorCode() {
		return errorCode;
	}

	public String getErrorDescription() {
		return errorDescription;
	}
	
	
	
	

}
