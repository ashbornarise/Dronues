# Firmware ESP32 - Dronues

Le code de l'ESP32 agit en tant que récepteur principal, mixeur de vol (en mode direct) et point d'accès WiFi.

## Fonctionnalités Implémentées
- **Point d'accès WiFi (SoftAP)** : Crée son propre réseau (`DroneControl`) auquel le téléphone se connecte.
- **Réception/Envoi UDP (JSON)** : Utilise la bibliothèque `ArduinoJson` pour traiter les commandes et envoyer la télémétrie (~10Hz).
- **Contrôle PWM des ESC** : Utilise `ESP32Servo` pour générer des signaux PWM propres (50Hz, 1000-2000µs) sur 4 broches GPIO.
- **Lecture Batterie ADC** : Mesure la tension de la LiPo via un diviseur de tension, lisse le signal (moyenne mobile) et calcule le pourcentage.
- **Télémétrie Simulée** : Pour compenser l'absence temporaire de capteurs (IMU, Baromètre), l'ESP32 extrapole la vitesse, l'altitude et le cap en fonction des commandes des joysticks.
- **Sécurités (Failsafe & Watchdog)** :
  - L'armement n'est possible que si la manette des gaz (Throttle) est au minimum.
  - Si aucun paquet UDP n'est reçu pendant plus de 500 ms, les moteurs sont automatiquement coupés (DISARM).

## Prérequis de Compilation
Le firmware a été développé pour l'environnement **Arduino IDE**.

### Bibliothèques nécessaires :
1. **ESP32Servo** de Kevin Harrington (Installer via le Gestionnaire de bibliothèques Arduino). *Essentiel pour utiliser les timers hardware de l'ESP32 pour le PWM.*
2. **ArduinoJson** de Benoit Blanchon (Version 6 ou 7).

### Type de Carte (Board) :
- Sélectionnez `DOIT ESP32 DEVKIT V1` ou `ESP32 Dev Module` dans l'Arduino IDE.

## Paramètres Modifiables (`drone_esp32.ino`)

Si vous avez besoin d'adapter le code, voici les constantes principales en haut du fichier :

```cpp
// Réseau WiFi
const char* SSID     = "DroneControl";
const char* PASSWORD = "drone1234";

// Broches des moteurs
const int ESC_PINS[4] = {12, 13, 14, 15}; // Moteurs FL, FR, RL, RR

// Broche pour lecture de tension batterie
const int BATTERY_PIN = 34;

// Ratio du diviseur de tension pour la télémétrie batterie
// Si vous utilisez R1=100k, R2=33k -> Ratio = 4.03
const float VOLTAGE_DIVIDER_RATIO = 4.03f; 
```

## Attention : Mixage Mode Direct (Sans FC)
Actuellement, le code effectue le mixage "Quadcopter X" basique :
```cpp
int fl = baseT - (pitch - 1500) + (roll - 1500) - (yaw - 1500);
```
Ce mixage traduit directement la commande joystick en vitesse moteur. **Il n'y a pas de gyroscope (PID)** pour stabiliser le drone. Ce mode est conçu pour tester les moteurs sur un banc. **Ne tentez pas de voler sans un contrôleur de vol (FC) ou un MPU6050 implémenté avec une boucle PID.**
