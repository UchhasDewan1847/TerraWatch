#!/bin/bash
# Runs once, when the server is created. Terraform fills in the values in $${...}
set -euo pipefail
export HOME=/root

dnf -y -q install docker openssl tar
# Amazon Linux has no package for this part of Docker. The checksum makes sure it is the right file
plugins=/usr/local/lib/docker/cli-plugins
mkdir -p $plugins
curl -fsSL -o $plugins/docker-compose https://github.com/docker/compose/releases/download/v5.8.1/docker-compose-linux-aarch64
echo "e169103deb35aa6633a78eca0a2a0658275d573dd689a33c839c71badfa00cce  $plugins/docker-compose" | sha256sum -c
chmod +x $plugins/docker-compose
systemctl enable --now docker

# Room for short peaks, for example while a new version starts
dd if=/dev/zero of=/swapfile bs=1M count=2048 status=none
chmod 600 /swapfile
mkswap -q /swapfile
swapon /swapfile
echo "/swapfile none swap sw 0 0" >> /etc/fstab

aws configure set region ${region}
mkdir -p /opt/terrawatch/releases
cat > /opt/terrawatch/settings.env <<SETTINGS
REGISTRY=${registry}
BUCKET=${bucket}
SITE_ADDRESS=${address}
WEB_URL=https://${address}
CHECK_URL=https://${address}
OPERATOR_EMAIL=${operator_email}
SETTINGS

# A backup every night, by the version that is running
cat > /etc/systemd/system/terrawatch-backup.service <<'UNIT'
[Unit]
Description=Back up TerraWatch
ConditionPathExists=/opt/terrawatch/current
[Service]
Type=oneshot
Environment=HOME=/root
ExecStart=/bin/sh -c 'exec /opt/terrawatch/releases/$(cat /opt/terrawatch/current)/infra/server/backup.sh daily'
UNIT
cat > /etc/systemd/system/terrawatch-backup.timer <<'UNIT'
[Unit]
Description=Back up TerraWatch every night
[Timer]
OnCalendar=*-*-* 02:30:00 UTC
Persistent=true
[Install]
WantedBy=timers.target
UNIT
systemctl daemon-reload
systemctl enable --now terrawatch-backup.timer
