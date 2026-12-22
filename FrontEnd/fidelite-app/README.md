# RoadMates · Front Fidélité (React + Vite)

Interface du microservice **Fidelite**. Même stack, même charte graphique et même organisation
que les fronts Reservation (`reservation-app`) et Trajets (`trajets-app`).

## Fonctionnalités

| Écran | Action | Appel Fidélité (via le Gateway) |
|---|---|---|
| Mon compte | Points, niveau (Bronze/Argent/Or), progression | `GET /fidelite/api/loyalty/accounts/user/{id}` |
| Mon compte | Créer le compte (sinon créé au 1er trajet/avis) | `POST /fidelite/api/loyalty/accounts?userId=` |
| Mon compte | Historique des points | `GET .../accounts/user/{id}/history` |
| Mon compte | Badges obtenus / à débloquer | `GET .../accounts/user/{id}/badges` + `GET .../badges` |
| Mon compte | Bonus de réputation (note) | `GET /avis/users/{id}/trust-score` |
| Récompenses | Échanger des points (portefeuille vérifié chez Paiement) | `POST .../accounts/redeem?userId=&rewardId=` |
| Mes trajets | Trajets où j'ai participé | `GET .../participants/user/{id}` + `GET /trajets/api/rides/{id}` |
| Mes trajets | Régler les points d'un trajet terminé | `POST .../rides/{rideId}/settle` |
| Administration | CRUD récompenses et badges, catalogue de démo | `/fidelite/api/loyalty/rewards`, `/badges` |

Les messages d'erreur métier (409 points insuffisants / plafond atteint / pas de portefeuille,
409 trajet non terminé, 503 Paiement indisponible...) sont affichés tels quels dans une notification.
Fidélité répond en ProblemDetail : le front lit le champ `detail`.

Le compte se rafraîchit tout seul toutes les 8 secondes (les points arrivent via RabbitMQ).

## Lancer

Prérequis : Eureka (peer1/peer2), Gateway (8888), Fidelite (8085). Paiement, Trajets et Avis pour le portefeuille,
le détail des trajets et le bonus de réputation.

```powershell
cd FrontEnd/fidelite-app
npm install
npm run dev
```

Ouvrir http://localhost:5175 (Reservation : 5173, Trajets : 5174).

Le sélecteur « Passager 1…5 / Conducteur 1…4 » remplace la connexion pour la démo (mêmes identifiants
que les deux autres fronts). Le catalogue est vide au départ : onglet Administration →
« Charger le catalogue de démonstration ».
