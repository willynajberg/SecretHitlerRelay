# SecretHitlerRelay

A relay server for [SecretHitler](https://github.com/willynajberg/SecretHitler). It connects players for online games without requiring hosts to forward ports, and stores player identities, statistics, and bans in MySQL.

The relay listens on TCP and UDP port **46730** inside the container. Set `RELAY_PORT` in `.env` to change the published port (default `46730`). Build the game with `-PrelayHost=your-hostname -PrelayPort=your-public-port`. Both TCP and UDP must be forwarded; if your provider adds another forwarding layer, the game uses the provider's public port.

## Running with Docker

Install Docker with Compose support. Create a `.env` file in this repository:

```dotenv
DB_USER=root
DB_ROOT_PASSWORD=replace-with-a-password
SECRET_KEY=replace-with-a-secret-key
RELAY_PORT=46730
```

Start the relay, MySQL, and Adminer:

```text
docker compose up --build -d
docker compose logs -f relay
```

Wait for `Service started` in the logs. Adminer is available at `http://localhost:82` (database server: `database`). Stop the services with `docker compose down`.

## Running without Docker

Install JDK 25 and MySQL, and set `JAVA_HOME`. Set these environment variables before starting the relay:

| Variable | Value |
| --- | --- |
| `SH_SECRET_KEY` | A secret key for generating player tokens |
| `SH_DATABASE_HOST` | MySQL hostname or IP address |
| `SH_DATABASE_PORT` | MySQL port, usually `3306` |
| `SH_DATABASE_USER` | MySQL username |
| `SH_DATABASE_PASSWORD` | MySQL password |

The database user must be able to create the `shdb` database and its tables, which the relay initializes automatically.

```text
gradlew.bat build
java -jar <path-to-jar>
```

Use the generated JAR in `build/libs/`. On Linux/macOS, use `./gradlew` instead of `gradlew.bat`.
