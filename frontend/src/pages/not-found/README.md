# Feature: Not found (404)

Branded client-side 404 for unknown React Router paths.

## Wire-up

`AppRoutes` catch-all in `src/app/routes.tsx`:

```tsx
<Route path="*" element={<NotFoundPage />} />
```

nginx/`try_files` still serves the SPA shell for deep links so this page can render.

## Files

- `NotFoundPage.tsx` — layout, messaging, focus management
- `NotFoundQuickLinks.tsx` — dashboard / audit / ranks / reports
- `NotFoundAuditForm.tsx` — optional URL → new audit
