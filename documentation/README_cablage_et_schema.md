# Câblage et Schémas

Ce document détaille comment relier les composants matériels en **Mode Direct (ESP32 -> ESC)**.

> ⚠️ **ATTENTION** : Retirez TOUJOURS les hélices des moteurs lors des tests sur table.

## Schéma Global (Mermaid)

```mermaid
graph TD
    subgraph Alimentation
        B[Batterie LiPo 3S 11.1V] -->|XT60| PDB[Power Distribution Board]
    end

    subgraph "Contrôle Logique"
        PDB -->|Module BEC 5V| ESP[ESP32]
        PDB -->|Pont Diviseur R1+R2| PIN34[ESP32 Pin 34 - ADC]
    end

    subgraph "Puissance & Moteurs"
        PDB -->|VCC 12V| ESC1[ESC 1]
        PDB -->|VCC 12V| ESC2[ESC 2]
        PDB -->|VCC 12V| ESC3[ESC 3]
        PDB -->|VCC 12V| ESC4[ESC 4]

        ESC1 -->|3 phases| M1[Moteur Avant-Gauche CW]
        ESC2 -->|3 phases| M2[Moteur Avant-Droit CCW]
        ESC3 -->|3 phases| M3[Moteur Arrière-Gauche CCW]
        ESC4 -->|3 phases| M4[Moteur Arrière-Droit CW]
    end

    subgraph "Signaux PWM"
        ESP -->|Pin 12| ESC1
        ESP -->|Pin 13| ESC2
        ESP -->|Pin 14| ESC3
        ESP -->|Pin 15| ESC4
    end

    %% Masses communes obligatoires
    ESP -.->|GND Commun| PDB
    ESC1 -.->|GND Signal| ESP
    ESC2 -.->|GND Signal| ESP
    ESC3 -.->|GND Signal| ESP
    ESC4 -.->|GND Signal| ESP
```

## Description détaillée des connexions

### 1. Alimentation de l'ESP32
L'ESP32 fonctionne en 3.3V logique mais peut généralement être alimenté via sa broche `VIN` ou `5V` (si équipée d'un régulateur interne).
- Vous devez utiliser un module régulateur abaisseur (BEC) branché sur la batterie/PDB pour fournir du **5V stable** à la broche `5V` (ou `VIN`) de l'ESP32.
- **Règle d'or** : Connectez impérativement toutes les masses (`GND`) ensemble. La masse de la batterie, du PDB, des ESC et de l'ESP32 doivent être reliées pour avoir un référentiel commun.

### 2. Signaux PWM vers les ESC
Chaque ESC dispose d'un petit fil de signal (souvent blanc ou jaune) et d'un fil de masse signal (souvent noir ou brun).
- Connecter le fil signal du **Moteur Avant-Gauche** au GPIO **12**.
- Connecter le fil signal du **Moteur Avant-Droit** au GPIO **13**.
- Connecter le fil signal du **Moteur Arrière-Gauche** au GPIO **14**.
- Connecter le fil signal du **Moteur Arrière-Droit** au GPIO **15**.
- Reliez tous les fils de masse signal des ESC à une broche `GND` de l'ESP32.

### 3. Diviseur de tension (Capteur Batterie)
L'ADC de l'ESP32 supporte au maximum **3.3V**. Une LiPo 3S monte à **12.6V**. Si vous branchez directement la batterie sur la pin 34, l'ESP32 sera détruit.
Vous devez créer un diviseur de tension avec deux résistances (R1 et R2) :
```text
(Batterie +) -----> [ R1 : 100 kΩ ] -----> (Point milieu) -----> [ R2 : 33 kΩ ] -----> (GND)
                                                |
                                                +-----> (ESP32 Pin 34)
```
*Calcul* : Vout = Vin * (R2 / (R1 + R2)) = 12.6V * (33 / 133) = ~3.12V.
Ceci est sûr pour la broche 34. Le code ESP32 intègre la constante `VOLTAGE_DIVIDER_RATIO = 4.03` (soit 133/33) pour retrouver la vraie tension.
