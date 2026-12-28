# CI helpers
- `get-testmod.sh`: builds the client test mod from source for Minecraft versions it has no release for yet.
- `server-test.sh`: starts a Minecraft server with LogicLib, waits for it to finish starting, stops it, and fails if LogicLib didn't load or logged an error. Used by `.github/workflows/build.yml`.
