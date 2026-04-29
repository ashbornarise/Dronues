# Dronues - Documentation Générale

## Vue d'ensemble
Le projet **Dronues** est un système complet de contrôle de drone via WiFi (UDP) comprenant une application mobile Android (interface type "Cockpit") et un firmware embarqué pour ESP32. 

Dans cette configuration "Mode 1 (Direct)", l'ESP32 génère directement les signaux PWM pour contrôler les 4 ESC (Electronic Speed Controllers) du drone, sans passer par un contrôleur de vol (FC).

## Objectifs du projet
- Fournir une interface de contrôle moderne, inspirée de l'aéronautique (jauges, indicateurs en temps réel, boussole).
- Assurer une communication robuste et à faible latence (UDP) avec retour haptique.
- Permettre la lecture des données télémétriques (batterie, altitude simulée, vitesse simulée) en temps réel.
- Construire une base évolutive pour l'ajout ultérieur de capteurs réels (IMU, Baromètre, GPS) ou l'interface avec un contrôleur de vol dédié (ex: Beerotor F3 via PPM).

## Architecture Globale

```mermaid
graph TD
    subgraph "Application Mobile Android"
        A[Cockpit UI\nJoysticks & Gauges] <-->|JSON via UDP| B[UdpManager]
        B --> C[DroneViewModel]
        C --> A
    end

    subgraph "Système Drone"
        D[ESP32\nAccess Point WiFi] <-->|JSON via UDP| B
        D -->|PWM 50Hz| E[ESC 1 - Avant Gauche]
        D -->|PWM 50Hz| F[ESC 2 - Avant Droit]
        D -->|PWM 50Hz| G[ESC 3 - Arrière Gauche]
        D -->|PWM 50Hz| H[ESC 4 - Arrière Droit]
        
        I[Batterie LiPo 3S] --> J[Power Distribution Board]
        J --> E
        J --> F
        J --> G
        J --> H
        J -->|Diviseur de tension| K[ESP32 ADC Pin 34]
        J -->|Régulateur 5V| D
    end
```

## Composants Matériels Actuels
1. **Microcontrôleur** : ESP32 (gestion du WiFi, traitement JSON, signaux PWM, lecture ADC).
2. **Moteurs** : 4 x Moteurs Brushless A2212/10T 1400KV.
3. **ESC** : 4 x Contrôleurs de vitesse électroniques compatibles PWM (50Hz).
4. **Batterie** : LiPo 3S (11.1V nominal, ~12.6V pleine charge).
5. **PDB** : Carte de distribution de puissance (fournissant 12V aux ESC et idéalement 5V via un BEC pour l'ESP32).

## Fichiers de Documentation
Pour plus de détails, veuillez consulter :
- [README_app_mobile.md](README_app_mobile.md) : Compilation, installation et architecture de l'application Android.
- [README_ESP32.md](README_ESP32.md) : Flashage du firmware, bibliothèques et configuration WiFi.
- [README_cablage_et_schema.md](README_cablage_et_schema.md) : Schéma de câblage complet et détails des broches.
- [ameliorations_et_suggestions.md](ameliorations_et_suggestions.md) : Pistes d'évolution futures (matériel, logiciel, UX).
