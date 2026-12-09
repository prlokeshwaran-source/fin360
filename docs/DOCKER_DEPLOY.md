# Deploy with Docker Compose

## Requirements

- Docker Engine with the Compose plugin
- A strong JWT secret

The Compose file runs the API and a persistent MongoDB replica set. The replica set is needed for banking operations that use MongoDB transactions.

## Configure and start

Create a `.env` file beside `compose.yaml`:

```dotenv
JWT_SECRET=replace-with-a-long-random-secret
APP_PORT=8080

# Optional integrations. Configure these to enable their related features.
KYC_ENCRYPTION_KEY=
GEMINI_API_KEY=
AWS_REGION=us-east-1
CASHFREE_CLIENT_ID=
CASHFREE_CLIENT_SECRET=
CASHFREE_WEBHOOK_SECRET=

# Optional: override the bundled MongoDB service with a managed replica set.
# MONGODB_URI=mongodb+srv://user:password@cluster.example/fin?retryWrites=true&w=majority
```

Generate a random JWT secret, for example with `openssl rand -base64 48`. For KYC uploads, set `KYC_ENCRYPTION_KEY` to Base64 encoding of exactly 32 random bytes. Keep `.env` private and out of source control.

Start the deployment:

```sh
docker compose up --build -d
```

Follow startup logs:

```sh
docker compose logs -f app
```

The API will be available at `http://localhost:${APP_PORT:-8080}`. Stop it with `docker compose down`; the MongoDB data volume remains. To remove the database volume too, use `docker compose down -v`.

For a public production deployment, put the app behind HTTPS and use a managed MongoDB replica set with backups. Set `MONGODB_URI` to that connection string and remove the local `mongo` service/dependency from Compose. Configure production Cashfree credentials and webhook settings separately from sandbox credentials.
