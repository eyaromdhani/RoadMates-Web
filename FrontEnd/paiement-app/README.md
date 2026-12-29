# RoadMates · Paiement

Application React et Vite pour consulter le solde d’un passager, créer ou recharger
son portefeuille et filtrer l’historique des opérations. Elle fonctionne indépendamment
des autres applications de `FrontEnd`.

## Démarrage

Démarrer le Gateway RoadMates et le service Paiement avec leurs dépendances.
Depuis la racine du dépôt, exécuter les commandes suivantes.

```powershell
cd FrontEnd/paiement-app
npm ci
npm run dev
```

Ouvrir [Paiement](http://localhost:5178) et sélectionner un passager.
Les boutons de montant remplissent le champ. Le bouton **Recharger** enregistre
l’opération dans la base du service Paiement.

Vite transmet les requêtes `/api` au Gateway sur `http://localhost:8888`.
Le service Reservation fournit les villes et les numéros de réservation de
l’historique lorsqu’il est disponible. Le solde et les opérations sont actualisés
toutes les huit secondes.

Pour vérifier la compilation, lancer `npm run build` dans ce dossier.
