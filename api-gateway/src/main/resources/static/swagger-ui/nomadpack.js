SwaggerUIBundle({
  dom_id: "#swagger-ui",
  urls: [
    { name: "Каталог и гардероб", url: "/openapi/catalog.json" },
    { name: "Аккаунты и вход", url: "/openapi/identity.json" },
    { name: "Экспедиции", url: "/openapi/expeditions.json" },
    { name: "Аренда", url: "/openapi/rentals.json" }
  ],
  presets: [SwaggerUIBundle.presets.apis, SwaggerUIStandalonePreset],
  layout: "StandaloneLayout",
  validatorUrl: null,
  defaultModelsExpandDepth: -1,
  displayRequestDuration: true
});
