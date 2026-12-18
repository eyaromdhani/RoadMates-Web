# 🚗 RoadMates – Covoiturage Web

Architecture Web Distribuée – Atelier Eureka & Actuator
Année universitaire : 2026–2027


## 👥 Équipe :

Eya Allah Romdhani       --> Recherche & Réservation

Omaima Zaghouani         --> Trajets

Mohamed Aziz Bouslama    --> Avis & Réputation

Rayen Samoud             --> Fidélité & Récompenses

Mohamed Hedi Mehdoui     --> Incidents & Accidents

Fedi Mouelhi             --> Paiement

Eya Allah Romdhani       --> Notification & Messagerie (microservice partagé)

## ⚙️ Prérequis

JDK 17 ou supérieur

Maven (ou le wrapper mvnw fourni)

IntelliJ IDEA

Docker Desktop

PostgreSQL

MongoDB

Spring Boot 3.5.7

Spring Cloud 2025.0.0

## 🚀 Lancer le projet

### 1. Une seule fois : fichier `hosts`
Ouvrir le Bloc-notes **en administrateur**, ouvrir `C:\Windows\System32\drivers\etc\hosts` et ajouter :
```
127.0.0.1 peer1
127.0.0.1 peer2
```

### 2. Infrastructure Docker (Postgres + Mongo + RabbitMQ)
Depuis la racine du dépôt :
```
docker compose up -d
```
Les bases `paiementdb`, `trajetsdb`, `reservationdb`, `fidelitedb` sont créées automatiquement au premier lancement.
Si le volume Postgres existait déjà avant, créer les bases manquantes :
```
docker exec roadmates-postgres psql -U postgres -c "CREATE DATABASE trajetsdb;" -c "CREATE DATABASE reservationdb;" -c "CREATE DATABASE fidelitedb;"
```

### 3. Ordre de démarrage
1. Eureka : `Eureka-peer1` (8761) puis `Eureka-peer2` (8762)
2. Microservices Spring : Trajets, Reservation, Paiement, Avis, Fidelite, Incidents
3. Notification (Node.js) : dans `Eureka_RoadMates/Notification` → `npm install` puis `npm start`
4. Gateway (8888) en dernier

Toutes les requêtes passent par le Gateway : `http://localhost:8888/<service>/...`
Swagger unifié : http://localhost:8888/swagger-ui.html — RabbitMQ : http://localhost:15672

## 🌿 Organisation Git (Homework 7)
- `main` = base commune, on n'y pousse que par Pull Request.
- Une branche par membre : `trajets`, `reservation`, `paiement`, `avis`, `fidelite`, `incidents` (+ `notification` pour la partie groupe).
- Chacun ne commite **que son module** : `git add Eureka_RoadMates/<Module>` (jamais `git add -A`).
- Captures d'écran : `images/HW7/<Module>/`.
- Avant une Pull Request : `git fetch origin` puis `git merge origin/main`.

Dashboard Eureka

Accédez au dashboard depuis votre navigateur :

http://localhost:8761

## 📸 Eureka Dashboard

![Eureka Dashboard](images/Dashboard_Eureka.png)


## Test du CRUD – Recherche & Réservation
![CRUD_MS_Reservation](images/CRUD_MS_Reservation.png)


## 📁 Structure du dépôt

```text
Covoiturage-web/
├── BackEnd/
├── FrontEnd/
├── Documentation/
├── images/
└── Eureka_RoadMates/
    ├── Trajets/
    ├── Reservation/
    ├── Paiement/
    ├── Fidelite/
    ├── Avis/
    ├── Incidents/
    └── Eureka_RoadMates/
```


