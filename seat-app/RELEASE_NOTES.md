# SEAT v1.0.43

- Adds a translucent, glass-inspired finish to the dashboard cards and dock, using static highlights instead of backdrop blur to limit rendering overhead.
- Moves the speed card higher and reduces its size in full and split-screen layouts.
- Refreshes the ambient-light panel and buttons with matching translucent styling, a more compact split-screen layout and an always-visible Close button.
- Places day, date and weather in a left card, and time, greeting and the day/night control in a right card, sized for full and split-screen windows.
- Flashes the fuel icon yellow in the remaining-range display at 80 km or less instead of showing a separate low-fuel button. Tapping the low-range display opens settings.
- Keeps the full-width bottom dock and centered range display.
- Retains the ambient controls and reverse rendering behavior.

The layout and reverse behavior require testing on the head unit. Debug APKs
signed with a different key may require uninstalling the old app, potentially
erasing settings.
