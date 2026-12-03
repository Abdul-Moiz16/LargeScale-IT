#!/usr/bin/env bash
# turns a fresh CSlab VM (Debian 13) into our deploy target; safe to run more than once
# usage: ./setup-vm.sh [runner token]   (token from GitLab: Settings > CI/CD > Runners, only needed the first time)
set -euo pipefail

GITLAB_URL="https://gitlab.maastrichtuniversity.nl"
TOKEN="${1:-}"

# podman builds and runs containers, podman-compose reads compose.yml, git lets the runner check out the repo
sudo apt-get update
sudo apt-get install -y podman podman-compose git curl

# the runner program
if [ ! -x /usr/local/bin/gitlab-runner ]; then
  sudo curl -L --output /usr/local/bin/gitlab-runner https://gitlab-runner-downloads.s3.amazonaws.com/latest/binaries/gitlab-runner-linux-amd64
  sudo chmod +x /usr/local/bin/gitlab-runner
fi

# an unprivileged user that runs the jobs
if ! id gitlab-runner >/dev/null 2>&1; then
  sudo useradd --comment 'GitLab Runner' --create-home gitlab-runner --shell /bin/bash
fi

# the lab's default logout script breaks the runner's shell jobs
sudo rm -f /home/gitlab-runner/.bash_logout

# the runner as a system service that starts at boot
if [ ! -f /etc/systemd/system/gitlab-runner.service ]; then
  sudo gitlab-runner install --user=gitlab-runner --working-directory=/home/gitlab-runner
fi
sudo gitlab-runner start

# connect the runner to our project, only if it is not registered yet
if ! sudo grep -q "$GITLAB_URL" /etc/gitlab-runner/config.toml 2>/dev/null; then
  if [ -z "$TOKEN" ]; then
    echo "runner not registered yet: run again with the runner token as argument" >&2
    exit 1
  fi
  sudo gitlab-runner register --non-interactive --url "$GITLAB_URL" --token "$TOKEN" --executor shell --name "$(hostname)"
fi

# keep the runner user's containers running although nobody logs in as that user
sudo loginctl enable-linger gitlab-runner

# let rootless containers use port 80 (the lab firewall only opens 22, 80 and 443), also after a reboot
echo "net.ipv4.ip_unprivileged_port_start=80" | sudo tee /etc/sysctl.d/99-unprivileged-ports.conf >/dev/null
sudo sysctl --system >/dev/null

# after a reboot, start containers that have a restart policy (ours: restart: always) again
sudo -u gitlab-runner bash -c 'XDG_RUNTIME_DIR=/run/user/$(id -u) systemctl --user enable podman-restart.service'

echo "vm ready"