# RoadMates · Front Trajets (React + Vite)

Interface du parcours **conducteur** du microservice **Trajets**. Même stack, même charte
graphique et même organisation que le front Reservation (`reservation-app`).

## Fonctionnalités

| Écran | Action | Appel Trajets (via le Gateway) |
|---|---|---|
| Mes trajets | Lister mes trajets | `GET /trajets/api/rides/driver/{id}` |
| Mes trajets | Modifier (ville, date, places, prix) | `PUT /trajets/api/rides/{id}` |
| Mes trajets | Démarrer | `POST /trajets/api/rides/{id}/start` |
| Mes trajets | Terminer (bilan : remplissage, revenu) | `POST /trajets/api/rides/{id}/complete` |
| Mes trajets | Annuler (pénalité, remboursement) | `POST /trajets/api/rides/{id}/cancel` |
| Mes trajets | Supprimer (trajet annulé ou terminé) | `DELETE /trajets/api/rides/{id}` |
| Publier | Publier un trajet | `POST /trajets/api/rides` |
| Véhicules | Lister / ajouter / modifier / supprimer | `/trajets/api/rides/vehicles...` |
| Statistiques | Ma note de conducteur | `GET /avis/users/{id}/trust-score` |

Les messages d'erreur des règles métier (409 réservations confirmées, 403 note trop basse,
403 incident grave, 503 Reservation indisponible...) sont affichés tels quels dans une notification.

La liste se rafraîchit toute seule toutes les 8 secondes : les places et les statuts changent
avec les événements RabbitMQ (réservations, incidents).

## Lancer

Prérequis : Eureka (peer1/peer2), Gateway (8888) et Trajets démarrés (Avis pour la note).

```powershell
cd FrontEnd/trajets-app
npm install
npm run dev
```

Ouvrir http://localhost:5174 (le front Reservation reste sur http://localhost:5173).

Le serveur Vite relaie `/api/...` vers le Gateway (`http://localhost:8888`) : aucune configuration CORS.

Le sélecteur « Conducteur 1…4 » remplace la connexion pour la démo. Il envoie l'UUID choisi
dans l'en-tête `X-User-Id`, comme le ferait le Gateway avec un JWT.
