#!/usr/bin/env bash
# Prepara Google Cloud para que GitHub Actions suba los AAB de WakeAgenda a Google Play SIN claves descargables:
# GitHub se identifica con su token OIDC (federación de identidades) y actúa como la cuenta de servicio play-publisher.
# Solo el repo pabloprietorecio-afk/WakeAgenda (id 1427370306) puede usarla. Se puede ejecutar varias veces.
# Uso, en Cloud Shell:  curl -sL https://raw.githubusercontent.com/pabloprietorecio-afk/WakeAgenda/main/scripts/play-publisher-setup.sh | bash
set -euo pipefail
REPO_ID=1427370306
SA_NAME=play-publisher
POOL=github
PROVIDER=wakeagenda

PROJECT=""
for p in wakeagenda-play-publisher wakeagenda-play-pprecio "wakeagenda-play-$RANDOM"; do
  if gcloud projects describe "$p" >/dev/null 2>&1; then PROJECT=$p; break; fi
  if gcloud projects create "$p" --name="WakeAgenda Play" >/dev/null 2>&1; then PROJECT=$p; break; fi
done
[ -n "$PROJECT" ] || { echo "ERROR: no he podido crear el proyecto"; exit 1; }
echo "Proyecto: $PROJECT"
gcloud config set project "$PROJECT" >/dev/null 2>&1
NUM=$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')

echo "Activando APIs (Google Play Android Developer, IAM, STS)…"
gcloud services enable androidpublisher.googleapis.com iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com

SA="$SA_NAME@$PROJECT.iam.gserviceaccount.com"
if ! gcloud iam service-accounts describe "$SA" >/dev/null 2>&1; then
  gcloud iam service-accounts create "$SA_NAME" --display-name="WakeAgenda Play publisher"
  sleep 15
fi

if ! gcloud iam workload-identity-pools describe "$POOL" --location=global >/dev/null 2>&1; then
  gcloud iam workload-identity-pools create "$POOL" --location=global --display-name="GitHub Actions"
fi
if ! gcloud iam workload-identity-pools providers describe "$PROVIDER" --location=global --workload-identity-pool="$POOL" >/dev/null 2>&1; then
  gcloud iam workload-identity-pools providers create-oidc "$PROVIDER" --location=global --workload-identity-pool="$POOL" \
    --display-name="WakeAgenda repo" --issuer-uri="https://token.actions.githubusercontent.com" \
    --attribute-mapping="google.subject=assertion.sub,attribute.repository_id=assertion.repository_id" \
    --attribute-condition="assertion.repository_id=='$REPO_ID'"
fi
gcloud iam service-accounts add-iam-policy-binding "$SA" --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/projects/$NUM/locations/global/workloadIdentityPools/$POOL/attribute.repository_id/$REPO_ID" >/dev/null

clear
echo "============ LISTO ============"
echo "PROVEEDOR=projects/$NUM/locations/global/workloadIdentityPools/$POOL/providers/$PROVIDER"
echo "CUENTA=$SA"
echo "==============================="
