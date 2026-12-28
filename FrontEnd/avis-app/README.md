# RoadMates · Frontend Avis & Réputation (`avis-app`)

Interface React + TypeScript pour le microservice **Avis** (`Eureka_RoadMates/Avis`).

## Prérequis & Configuration

1. Copier `.env.example` en `.env` si besoin (valeurs par défaut prêtes pour le développement local) :
   - `VITE_API_BASE_URL=/api/avis`
   - `VITE_GATEWAY_URL=http://localhost:8888`
   - `VITE_PORT=5175`
2. Installer et lancer :
   ```bash
   npm install
   npm run dev
   ```
   Application accessible sur **http://localhost:5175**.

## Architecture

- `src/types/avis.ts` : types TypeScript des DTOs et entités du microservice Avis.
- `src/services/http.ts` : client HTTP central (gestion des statuts `403`, `404`, `409`, `410` via `ApiError`).
- `src/services/` : un service par ressource (`reviewsService.ts`, `reviewRightsService.ts`, `trustScoreService.ts`, `ridesService.ts`, `dashboardService.ts`).
- `src/components/shared/RideReliabilityCard.tsx` : composant réutilisable (`<RideReliabilityCard rideId="..." />`) intégrable dans les pages de trajet des autres frontends.

## Créer des données de démonstration via l'API (sans données en dur)

Vous pouvez utiliser l'onglet **Admin / Démo** de l'application ou exécuter ces requêtes via le Gateway (`http://localhost:8888/avis`) :

```bash
# 1. Créer un droit d'avis manuel (ex. passager "1" évalue conducteur "11111111-1111-1111-1111-111111111111")
curl -X POST http://localhost:8888/avis/review-rights \
  -H "Content-Type: application/json" \
  -d '{"rideId":"ride-demo-1","reviewerId":"1","revieweeId":"11111111-1111-1111-1111-111111111111"}'

# 2. Ou générer automatiquement les 2 droits depuis une réservation terminée
curl -X POST http://localhost:8888/avis/review-rights/from-booking/<BOOKING_ID>

# 3. Publier un avis (consomme le droit PENDING et calcule le TrustScore)
curl -X POST http://localhost:8888/avis/reviews \
  -H "Content-Type: application/json" \
  -d '{"rideId":"ride-demo-1","reviewerId":"1","revieweeId":"11111111-1111-1111-1111-111111111111","rating":5,"comment":"Trajet ponctuel et agréable"}'
```
