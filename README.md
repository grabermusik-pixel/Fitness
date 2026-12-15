# Fitness

Eigene Fitness- und Gesundheits-App für Android (Handy, auch Galaxy Fold) und Wear OS (Pixel Watch).

- **Handy (`app`)**: Gesundheit (Tagesform, Schlafwert, Energie, Monitor), Fitness, Ziele mit Trainingsplan und Meilensteinen, Analyse, Quellen (Health Connect, Oura-Brücke).
- **Uhr (`wear`)**: Tagesziele, Tagesform, Plan, Training mit Health Services, Gewicht, Nachfrage.

Jeder Push auf `main` baut beide APKs. Die fertigen Dateien liegen im Branch `ergebnis`:
`Fitness.apk` (Handy) und `Fitness-Uhr.apk` (Uhr). Beide sind mit demselben Schlüssel signiert, sonst können Handy und Uhr keine Daten tauschen.
