# Paiement RoadMates

Ouvrir [le tableau de bord Paiement](http://localhost:8888/paiement/index.html) via le Gateway.
Spring Boot sert les fichiers de `src/main/resources/static`. Les appels HTTP passent par le
Gateway sur la même origine. Aucun serveur npm supplémentaire n’est nécessaire pour Paiement.

## Démarrage local

1. Démarrer PostgreSQL, MongoDB, RabbitMQ, Eureka et le Gateway du projet.
2. Lancer Trajets, Reservation, Fidelite, Avis, Incidents et Notification pour le parcours complet.
3. Lancer `PaiementApplication` avec un JDK 17 ou exécuter `.\mvnw.cmd spring-boot:run` dans ce dossier.
4. Attendre l’enregistrement des services dans Eureka, puis ouvrir la page ci-dessus.

Les liens vers les applications de l’équipe utilisent leurs ports Vite par défaut.
Pour les ouvrir, lancer `npm ci` puis `npm run dev` dans les dossiers correspondants.

| Application | Dossier à la racine | Port |
| --- | --- | --- |
| Réservations | `FrontEnd/reservation-app` | 5173 |
| Trajets | `FrontEnd/trajets-app` | 5174 |
| Fidélité | `FrontEnd/fidelite-app` | 5175 |

## Essai avec le portefeuille virtuel

Les comptes du sélecteur servent à la démonstration locale. Les opérations sont enregistrées
dans les bases des services. Les données locales ne font pas partie du dépôt.

1. Choisir un passager numéroté, créer son portefeuille si nécessaire et le recharger.
2. Dans **Trajets**, choisir un départ ouvert à plus de deux heures. Si la liste est vide,
   publier un trajet avec un véhicule dans l’application Trajets puis actualiser la page.
3. Cliquer sur **Réserver**, choisir les places puis la destination. Le tarif dépend de
   l’arrêt sélectionné. Confirmer dans les 15 minutes. Passé ce délai, refaire la réservation.
4. Vérifier la réservation confirmée, le montant protégé, le solde et l’historique.
   Dans **Notifications**, actualiser les alertes après le traitement asynchrone.
5. Pour tester le remboursement, sélectionner **Rembourser** puis **Annuler et rembourser**.
   Cette action annule la réservation. Le montant dépend du délai avant le départ.
6. Pour tester le versement, conserver une autre réservation payée, démarrer le trajet
   dans la fenêtre de départ puis le terminer depuis Trajets. Le règlement automatique peut
   avoir déjà versé les fonds. Un incident grave ouvert peut bloquer le versement.

Lancer les tests du module avec `.\mvnw.cmd test`.
