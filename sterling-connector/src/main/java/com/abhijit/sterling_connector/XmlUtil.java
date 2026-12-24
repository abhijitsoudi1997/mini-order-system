package com.abhijit.sterling_connector;

import java.io.StringReader;
import java.io.StringWriter;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.xml.sax.InputSource;

public final class XmlUtil {

    private XmlUtil() {}

    private static DocumentBuilder builder() throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        // Security: block DOCTYPE/external entities (prevents XXE attacks)
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        // Report parse errors only as exceptions; don't print "[Fatal Error]" to the console
        builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler());
        return builder;
    }

    // Creates an empty document with the given root element, e.g. <Order/>
    public static Document newDocument(String rootName) {
        try {
            Document doc = builder().newDocument();
            doc.appendChild(doc.createElement(rootName));
            return doc;
        } catch (Exception e) {
            throw new IllegalStateException("Could not create XML document", e);
        }
    }

    // Parses an XML string into a Document
    public static Document parse(String xml) {
        try {
            return builder().parse(new InputSource(new StringReader(xml)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not parse XML: " + xml, e);
        }
    }

    // Converts a Document back into an XML string
    public static String toXmlString(Document doc) {
        try {
            Transformer transformer = TransformerFactory.newInstance().newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            StringWriter writer = new StringWriter();
            transformer.transform(new DOMSource(doc), new StreamResult(writer));
            return writer.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Could not convert XML to string", e);
        }
    }
}