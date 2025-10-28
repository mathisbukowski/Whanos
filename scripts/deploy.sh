#!/usr/bin/env bash
set -euo pipefail

IMAGE=${1:-}
APP=${2:-}
NAMESPACE=${3:-whanos}
WHANOS_YML=${4:-./whanos.yml}

if [[ -z "$IMAGE" || -z "$APP" ]]; then
  echo "Usage: $0 <image> <app-name> [namespace] [whanos.yml path]" >&2
  exit 1
fi

export SERVICE_TYPE=${SERVICE_TYPE:-NodePort}

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" &> /dev/null && pwd)"

K8S_DIR="$SCRIPT_DIR/k8s"
if [[ ! -d "$K8S_DIR" ]]; then
  K8S_DIR="$SCRIPT_DIR/../k8s"
fi

if kubectl get ns "$NAMESPACE" >/dev/null 2>&1; then
  echo "Namespace $NAMESPACE exists"
else
  kubectl apply -f "$K8S_DIR/namespace.yml"
fi
kubectl apply -f "$K8S_DIR/rbac.yml"

"$SCRIPT_DIR/deploy_from_whanos.py" --image "$IMAGE" --app "$APP" --namespace "$NAMESPACE" --whanos-yml "$WHANOS_YML" --apply
