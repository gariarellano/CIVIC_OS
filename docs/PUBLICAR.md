# Publicar una versión

Android sólo actualiza una app si el APK nuevo tiene la misma firma que el instalado. Por eso todos los APK de
Civic OS se firman con una sola llave. La llave **no está en el repositorio** ni debe estarlo: quien la tenga puede
hacer pasar cualquier app por Civic OS, y si se pierde ya no se puede actualizar sin desinstalar.

La carpeta de la llave tiene dos archivos: `civic-os.p12` y `contrasena.txt`. Su huella pública está en
`app/firma-sha256.txt`, y el build de GitHub se detiene si el APK no la tiene.

## Una sola vez: darle la llave a GitHub
En el repositorio, Settings → Secrets and variables → Actions → New repository secret:

| Nombre | Valor |
|---|---|
| `CIVICOS_LLAVE_BASE64` | `civic-os.p12` en base64 |
| `CIVICOS_CONTRASENA` | lo que dice `contrasena.txt` |

Para copiar cada valor sin mostrarlo en pantalla, en PowerShell y dentro de la carpeta de la llave:

    [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\civic-os.p12")) | Set-Clipboard
    Get-Content contrasena.txt | Set-Clipboard

## Compilar en la PC con esa firma
`local.properties` (no se sube) lleva `civicos.firma=` con la ruta de la carpeta. Después: `./gradlew assembleRelease`.

## Cada versión
1. Subir `versionCode` y `versionName`, y escribir los cambios en `CHANGELOG.md`.
2. Llevar los cambios a `main`. GitHub prueba, compila, comprueba la firma y publica el Release.
3. El estéreo lo encuentra al abrir la app, cuando hay internet.
