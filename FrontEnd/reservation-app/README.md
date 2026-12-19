# RoadMates · Front Réservation (React + Vite)

Interface du parcours passager du microservice **Reservation** :
recherche de trajets (Trajets + note du conducteur via Avis), réservation (S1),
liste d'attente (S2), confirmation et paiement (S3), annulation avec remboursement (S4),
compte à rebours du blocage (A1), reconfirmation après changement d'horaire (A2),
fin de trajet (A3) et notifications en temps réel (Notification, G3).

## Lancer

Prérequis : Docker, Eureka peer1/peer2, Gateway (8888), Trajets, Reservation, Paiement,
Avis et Notification démarrés.

```powershell
cd FrontEnd/reservation-app
npm install
npm run dev
```

Ouvrir http://localhost:5173

Le serveur Vite relaie `/api/...` vers le Gateway (`http://localhost:8888`) :
aucune configuration CORS n'est nécessaire.

Le sélecteur « Passager 1…5 » en haut à droite remplace la connexion pour la démo.
