# Infrastructure

``` 
    whanos/
├── ansible/
│   ├── deploy.yml                 
│   ├── inventory/
│   │   └── hosts
│   ├── roles/
│   │   ├── docker/
│   │   │   ├── tasks/main.yml
│   │   │   └── defaults/main.yml
│   │   ├── docker-registry/
│   │   │   ├── tasks/main.yml
│   │   │   └── defaults/main.yml
│   │   ├── jenkins/
│   │   │   ├── tasks/main.yml
│   │   │   ├── defaults/main.yml
│   │   │   ├── templates/
│   │   │   │   └── jobs/
│   │   │   └── files/
│   │   │       └── plugins.txt
│   │   └── kubernetes/
│   │       ├── tasks/main.yml
│   │       └── defaults/main.yml
│   └── group_vars/
│       └── all.yml
├── images/
│   ├── c/
│   │   ├── Dockerfile.base
│   │   └── Dockerfile.standalone
│   ├── java/
│   ├── javascript/
│   ├── python/
│   └── befunge/
├── docs/
│   └── infrastructure.md
└── README.md
```