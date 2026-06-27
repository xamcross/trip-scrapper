// Production environment — apiBaseUrl points at the Cloudflare-fronted fly.io API.
// Cloudflare sits in front of https://<your-fly-app>.fly.dev and caches /api/* responses
// so the backend machine stays suspended between scrape runs.
// Replace the placeholder with your actual fly app hostname before deploying.
export const environment = {
  production: true,
  apiBaseUrl: 'https://tripscrapper-api.fly.dev',
};
