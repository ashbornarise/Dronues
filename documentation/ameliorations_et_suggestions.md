# Améliorations et Suggestions Futures

Le projet actuel fournit une excellente base fonctionnelle (interface moderne, communication réseau robuste, firmware structuré). Cependant, pour réaliser un drone véritablement volant et sécurisé, plusieurs évolutions matérielles et logicielles sont recommandées.

## 1. Améliorations Matérielles & Capteurs (Priorité Haute)

### Ajout d'un Gyroscope/Accéléromètre (IMU)
Actuellement, l'ESP32 pilote les moteurs en boucle ouverte (Mode Direct). Pour que le drone puisse voler, **il doit s'équilibrer seul en microsecondes**. 
- **Action** : Ajouter un module MPU6050 (ou MPU9250) connecté via I2C à l'ESP32.
- **Code** : Implémenter une boucle PID (Proportionnel, Intégral, Dérivé) dans le code de l'ESP32.

### Transition vers le FC Beerotor F3 (Alternative Recommandée)
Plutôt que d'écrire une boucle PID complexe sur l'ESP32, la meilleure approche est d'utiliser le **FC Beerotor F3** inclus dans la liste de matériel.
- **Principe** : L'ESP32 ne fait que recevoir le WiFi de l'application et génère un signal **PPM** (Pulse Position Modulation) ou **SBUS** qu'il envoie au FC.
- **Avantage** : Le FC (sous Betaflight/Cleanflight) gère parfaitement la stabilisation, les capteurs intégrés, et le pilotage des ESC. L'ESP32 devient juste un "Récepteur WiFi intelligent".

### Capteur d'Altitude Réelle
- **Action** : Ajouter un capteur barométrique type **BMP280** ou **BME280** (I2C) pour remplacer la télémétrie d'altitude simulée.

## 2. Améliorations Logicielles (ESP32)

### Télémétrie MAVLink
Remplacer le protocole JSON simple par le protocole standard de l'industrie **MAVLink**. 
- Permettrait à l'ESP32 de s'interfacer nativement avec des applications professionnelles (comme QGroundControl ou Mission Planner).

### Sécurité du Réseau (Chiffrement)
Le réseau SoftAP utilise actuellement le cryptage WPA2, mais les paquets UDP sont en clair.
- **Action** : Implémenter un système de jeton (Token) lors de l'armement ou un chiffrement AES léger pour éviter que quelqu'un d'autre sur le réseau WiFi ne prenne le contrôle.

## 3. Améliorations Application Mobile (UX/UI)

### Retour Vidéo (FPV)
- **Concept** : Si une caméra ESP32-CAM est ajoutée au drone, l'application pourrait intégrer une `WebView` ou un lecteur MJPEG au centre de l'interface (en fond derrière le graphique) pour afficher le flux vidéo en temps réel.

### Mode Débutant
- **Concept** : Brider virtuellement la vitesse (limiter le `throttle` max à 1600µs, et réduire l'amplitude de `pitch`/`roll`). L'application possède déjà un `FlightMode.STABILIZED` qui limite le débattement des joysticks.

### Alarmes Vocales
- **Concept** : Utiliser le `TextToSpeech` (TTS) natif d'Android pour annoncer "Batterie Faible", "Signal perdu", "Armé". Le retour haptique est déjà présent, la voix ajouterait un confort supplémentaire.

### Personnalisation des Thèmes
- Permettre à l'utilisateur de choisir entre le thème actuel "Dark Cockpit" (Neon Cyan/Yellow) et un thème plein jour (Light Mode pour la visibilité au soleil).
