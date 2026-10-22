FROM node:20-alpine AS build
WORKDIR /build
COPY package.json ./
RUN npm install
COPY . .
# Vite inlines VITE_* vars at build time, so the dev-auth-bypass toggle (see auth.tsx)
# has to arrive as a build arg, not a container runtime env var — nginx just serves
# static files, there's no server-side process left at runtime to read env from.
# Defaults keep the real Keycloak login path; see docs/AEROOPS_EXECUTION_PLAN_PHASE6.md
# Step 6.6 for re-disabling this once real login is confirmed working again.
ARG VITE_DEV_AUTH_BYPASS=false
ARG VITE_DEV_AUTH_BYPASS_ROLE=controller
ARG VITE_DEV_AUTH_BYPASS_USERNAME=demo.controller
# Mirrors the backend's aeroops.flightaware-feed.enabled flag (see application.yml) so
# DemoBanner.tsx can show the unverified-field-mapping note — this toggle has no effect
# on whether the API actually calls FlightAware; it only controls what the UI tells the
# user when the backend might be doing so.
ARG VITE_FLIGHTAWARE_ENABLED=false
# Mirrors the backend's aeroops.flightradar24-feed.enabled flag — see
# com.aeroops.feed.flightradar24 and docs/AEROOPS_EXECUTION_PLAN_PHASE9.md. Same
# build-time-only reasoning as VITE_FLIGHTAWARE_ENABLED above.
ARG VITE_FLIGHTRADAR24_FEED_ENABLED=false
ENV VITE_DEV_AUTH_BYPASS=${VITE_DEV_AUTH_BYPASS} \
    VITE_DEV_AUTH_BYPASS_ROLE=${VITE_DEV_AUTH_BYPASS_ROLE} \
    VITE_DEV_AUTH_BYPASS_USERNAME=${VITE_DEV_AUTH_BYPASS_USERNAME} \
    VITE_FLIGHTAWARE_ENABLED=${VITE_FLIGHTAWARE_ENABLED} \
    VITE_FLIGHTRADAR24_FEED_ENABLED=${VITE_FLIGHTRADAR24_FEED_ENABLED}
RUN npm run build

FROM nginx:1.27-alpine
COPY --from=build /build/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
