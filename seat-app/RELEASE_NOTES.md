# SEAT v1.0.39

- During reverse, hides and pauses only the 3D renderer instead of destroying
  and recreating the scene. The rest of the app is not put into idle mode by
  the reverse signal; the existing view resumes afterward.
- Retains the v1.0.38 ambient-light controls and other features.

The model and GPU resources remain allocated; this reduces rendering work but
does not free their memory. Reverse behavior and camera performance need testing
on the head unit. Android may still pause the app when the factory camera covers
it. Debug APKs signed with a different key may require uninstalling the old app,
potentially erasing settings.
