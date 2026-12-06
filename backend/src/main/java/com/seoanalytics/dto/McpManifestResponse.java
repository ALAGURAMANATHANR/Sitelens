package com.seoanalytics.dto;

import java.util.List;

/**
 * Machine-readable description of the read-only SiteLens agent tools. The tools are
 * exposed as ordinary JSON over HTTP so an MCP bridge or coding agent can call them
 * without a bespoke SDK.
 */
public record McpManifestResponse(
        String name,
        String version,
        String description,
        String transport,
        List<Tool> tools,
        List<String> limitations) {

    public record Tool(String name, String description, String method, String endpoint,
                       List<Parameter> parameters, String returns) {
    }

    public record Parameter(String name, String location, boolean required, String description) {
    }
}
