package com.abhijit.wms_simulator;


import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@Component
public class WmsFileProcessor {
	
	private static final Logger log = LoggerFactory.getLogger(WmsFileProcessor.class);
	
	private final long minFileAgeMs;
	
	private final ConnectorClient connector;
	private final Path inboundDir;
	private final Path processedDir;
	private final Path errorDir;
	public WmsFileProcessor(ConnectorClient connector, 
			@Value("${wms.inbound-dir}") Path inboundDir, 
			@Value("${wms.processed-dir}") Path processedDir, 
			@Value("${wms.error-dir}") Path errorDir,
			@Value("${wms.min-file-age-ms}") long minFileAgeMs) {
		this.connector = connector;
		this.inboundDir = inboundDir;
		this.processedDir = processedDir;
		this.errorDir = errorDir;
		this.minFileAgeMs = minFileAgeMs;
	}
	
	@Scheduled(fixedDelayString = "${wms.poll-interval-ms}")
	public void poll() {
		if(!Files.isDirectory(inboundDir)) {
			log.warn("Inbound folder {} not available - is the share mounted?", inboundDir);
			return;
		}
		
		List<Path> files;
		try (Stream<Path> s = Files.list(inboundDir)){
			files = s.filter(p -> p.getFileName().toString().endsWith(".xml"))
			         .filter(this::isComplete)
			         .sorted().toList();
			Files.createDirectories(processedDir);
			Files.createDirectories(errorDir);
			
		} catch(Exception e) {
			log.error("Cannot read {}: {}", inboundDir, e.toString());
			return;
		}
		
		if(!files.isEmpty()) {
			log.info("Found {} file(s) in {}", files.size(), inboundDir);
		}
		
		files.forEach(this::processFile);
	}
	
	private void processFile(Path file) {
		String name = file.getFileName().toString();
		
		try {
			List<String> orderNos = readOrderNos(file);
			if(orderNos.isEmpty()) {
				throw new IllegalArgumentException("No WmsOrder with orderNo in file");
			}
			
			for(String orderNo : orderNos) {
				shipOrder(orderNo);
			}
			move(file, processedDir);
			log.info("{} processed OK: {}", name, orderNos);
		} catch(ResourceAccessException e) {
            // connector not reachable: temporary - leave the file, retry next poll
			log.warn("{}: connector unreachable, will retry: {}", name, e.getMessage());
		} catch(RestClientResponseException e) {
			if(e.getStatusCode().is5xxServerError()) {
                // 503/504 from the connector = Sterling down or slow: temporary
				log.warn("{}: connector returned {}, will retry", name, e.getStatusCode().value());
			} else {
				fail(file, e.getStatusCode().value() + " " + e.getResponseBodyAsString());
			}
		} catch(Exception e) {
			fail(file, e.toString());
		}
	}
	
	private void shipOrder(String orderNo) {
		var release = connector.releaseOrder(orderNo);
		if(!"Released".equalsIgnoreCase(release.status())) {
			throw new IllegalStateException("Order " + orderNo + " not released, status: " + release.status());
		}
		
		var shipment = connector.createShipment(orderNo);
		var confirmed = connector.confirmShipment(shipment.shipmentKey());
		log.info("Order {} shipped: shipment {} ({}) status {}", orderNo, confirmed.shipmentNo(), confirmed.shipmentKey(), confirmed.status());
	}
	
    /** Works with or without Sterling's root wrapper: finds every WmsOrder in the file. */
	private List<String> readOrderNos(Path file) throws Exception {
		DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
		f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
		DocumentBuilder b = f.newDocumentBuilder();
		b.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
		Document doc;
		try (InputStream in = Files.newInputStream(file)){
			doc = b.parse(in);
		}
		NodeList orders = doc.getElementsByTagName("WmsOrder");
		log.debug("Root <{}>, WmsOrder elements found: {}",
		        doc.getDocumentElement().getNodeName(), orders.getLength());
		List<String> result = new ArrayList<>();
		for(int i = 0; i < orders.getLength(); i++) {
			String orderNo = ((Element) orders.item(i)).getAttribute("orderNo");
			if(!orderNo.isBlank()) {
				result.add(orderNo);
			}
		}
		return result;
	}
	
	private void fail(Path file, String reason) {
		String name = file.getFileName().toString();
		log.error("{} failed: {}", name, reason);
		try {
			move(file, errorDir);
			Files.writeString(errorDir.resolve(name + ".error.txt"), reason, StandardCharsets.UTF_8);
		} catch(Exception e) {
			log.error("Could not move {} to error folder: {}", name, e.toString());
		}
	}
	
	private void move(Path file, Path targetDir) throws Exception{
		Files.move(file, targetDir.resolve(file.getFileName()), StandardCopyOption.REPLACE_EXISTING);
	}
	
	/** Skip files still being written: last modified at least minFileAgeMs ago. */
	private boolean isComplete(Path p) {
	    try {
	        long age = System.currentTimeMillis() - Files.getLastModifiedTime(p).toMillis();
	        if (age < minFileAgeMs) {
	            log.debug("{} is only {} s old, waiting", p.getFileName(), age / 1000);
	            return false;
	        }
	        return true;
	    } catch (Exception e) {
	        return false;
	    }
	}

}

