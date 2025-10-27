#!/usr/bin/python3

import argparse
import os
import subprocess
import sys
from typing import Any, Dict, List, Optional

try:
    import yaml
except Exception as e:
    print("Missing dependency: pyyaml. Install with: pip install pyyaml", file=sys.stderr)
    raise


def load_whanos_config(path: str) -> Dict[str, Any]:
    if not os.path.exists(path):
        raise FileNotFoundError(f"whanos.yml not found at {path}")
    with open(path, "r", encoding="utf-8") as f:
        data = yaml.safe_load(f) or {}
    if not isinstance(data, dict):
        raise ValueError("whanos.yml must be a YAML mapping at top level")
    return data


def to_k8s_resources(resources_cfg: Optional[Dict[str, Any]]) -> Optional[Dict[str, Any]]:
    if not resources_cfg:
        return None
    resources: Dict[str, Any] = {}
    for key in ("requests", "limits"):
        if key in resources_cfg and isinstance(resources_cfg[key], dict):
            resources[key] = {str(k): str(v) for k, v in resources_cfg[key].items()}
    return resources or None


def make_deployment(app: str, image: str, replicas: int, ports: List[int], resources_cfg: Optional[Dict[str, Any]], namespace: str) -> Dict[str, Any]:
    container_ports = [{"containerPort": int(p)} for p in ports] if ports else None
    deployment: Dict[str, Any] = {
        "apiVersion": "apps/v1",
        "kind": "Deployment",
        "metadata": {
            "name": app,
            "namespace": namespace,
            "labels": {"app": app},
        },
        "spec": {
            "replicas": int(replicas),
            "selector": {"matchLabels": {"app": app}},
            "template": {
                "metadata": {"labels": {"app": app}},
                "spec": {
                    "containers": [
                        {
                            "name": app,
                            "image": image,
                            "ports": container_ports,
                            "resources": to_k8s_resources(resources_cfg),
                            "imagePullPolicy": "IfNotPresent",
                        }
                    ]
                },
            },
        },
    }
    containers = deployment["spec"]["template"]["spec"]["containers"][0]
    if containers.get("ports") is None:
        containers.pop("ports", None)
    if containers.get("resources") is None:
        containers.pop("resources", None)
    return deployment


SERVICE_TYPE_ENV = "SERVICE_TYPE"


def make_service(app: str, ports: List[int], namespace: str) -> Optional[Dict[str, Any]]:
    if not ports:
        return None
    service_type = os.getenv(SERVICE_TYPE_ENV, "NodePort")
    ports_spec = [
        {
            "name": f"p{int(p)}",
            "protocol": "TCP",
            "port": int(p),
            "targetPort": int(p),
        }
        for p in ports
    ]
    service: Dict[str, Any] = {
        "apiVersion": "v1",
        "kind": "Service",
        "metadata": {
            "name": f"{app}-svc",
            "namespace": namespace,
            "labels": {"app": app},
        },
        "spec": {
            "type": service_type,
            "selector": {"app": app},
            "ports": ports_spec,
        },
    }
    return service


def dump_yaml_docs(objs: List[Dict[str, Any]]) -> str:
    docs = []
    for obj in objs:
        docs.append(yaml.safe_dump(obj, sort_keys=False).strip())
    return "\n---\n".join(docs) + "\n"


def apply_with_kubectl(yaml_text: str, namespace: str) -> None:
    subprocess.run(["kubectl", "get", "ns", namespace], check=False, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    proc = subprocess.run(["kubectl", "apply", "-f", "-"], input=yaml_text.encode("utf-8"), check=True)
    if proc.returncode != 0:
        raise RuntimeError("kubectl apply failed")


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate/apply Kubernetes manifests from whanos.yml")
    parser.add_argument("--image", required=True, help="Container image to deploy (e.g., registry/app:tag)")
    parser.add_argument("--app", required=True, help="Application name (used for resource names/labels)")
    parser.add_argument("--namespace", default="whanos", help="Kubernetes namespace (default: whanos)")
    parser.add_argument("--whanos-yml", default="./whanos.yml", help="Path to whanos.yml (default: ./whanos.yml)")
    parser.add_argument("--apply", action="store_true", help="Apply to cluster (requires kubectl) instead of printing")

    args = parser.parse_args()

    cfg = load_whanos_config(args.whanos_yml)
    deployment_cfg = cfg.get("deployment") if isinstance(cfg, dict) else None

    if not deployment_cfg:
        print("No 'deployment' section found in whanos.yml; nothing to deploy.", file=sys.stderr)
        return 2

    replicas = int(deployment_cfg.get("replicas", 1))
    ports = deployment_cfg.get("ports", []) or []
    if not isinstance(ports, list):
        raise ValueError("deployment.ports must be a list of integers")
    ports = [int(p) for p in ports]
    resources_cfg = deployment_cfg.get("resources") if isinstance(deployment_cfg, dict) else None

    dep = make_deployment(args.app, args.image, replicas, ports, resources_cfg, args.namespace)
    svc = make_service(args.app, ports, args.namespace)
    objs: List[Dict[str, Any]] = [dep]
    if svc:
        objs.append(svc)

    yaml_text = dump_yaml_docs(objs)

    if args.apply:
        try:
            apply_with_kubectl(yaml_text, args.namespace)
        except FileNotFoundError:
            print("kubectl not found. Print the manifests instead:\n", file=sys.stderr)
            sys.stdout.write(yaml_text)
            return 1
    else:
        sys.stdout.write(yaml_text)

    return 0


if __name__ == "__main__":
    sys.exit(main())

