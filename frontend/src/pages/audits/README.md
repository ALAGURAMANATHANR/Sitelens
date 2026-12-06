# Feature: Site audits

**Plain language:** Paste a URL, crawl the page’s HTML, get a health score and a fix list.

## Screens

- `SiteAuditPage` — history list
- `NewAuditPage` — URL form + run (`POST /api/audits`)
- `AuditReportPage` — findings, filters, agent brief export
- `components/` — findings UI, scope note, category scores

## Inputs / outputs

- **In:** Absolute http(s) URL  
- **Out:** Stored audit + report JSON  

Works **without** SerpApi/DataForSEO. PageSpeed extras need `PAGESPEED_API_KEY`. Soft gate may limit runs in the browser.
