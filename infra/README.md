# infra

## 로컬 개발 환경

필요한 것: [Docker Desktop](https://www.docker.com/products/docker-desktop/)

```bash
cd infra
cp .env.example .env      # 처음 한 번만
docker compose up -d      # PostgreSQL, Redis 실행
docker compose ps         # 상태 확인 (healthy가 보이면 준비 완료)
docker compose down       # 종료 (데이터는 볼륨에 남음)
docker compose down -v    # 종료 + 데이터 삭제
```

| 서비스 | 주소 | 용도 |
|---|---|---|
| PostgreSQL 17 | `localhost:5432` | 주 데이터베이스 (Phase 1부터 사용) |
| Redis 7 | `localhost:6379` | 채팅 Pub/Sub, 캐시 (Phase 4부터 사용) |

포트는 `127.0.0.1`에만 열려 있어서 같은 와이파이의 다른 기기에서는 접속할 수 없습니다.

## 운영 환경

Azure for Students의 VM 1대(B1s)에 Docker Compose로 올립니다. 자세한 내용과 배포 명령은 [deploy/README.md](deploy/README.md)에 있습니다.

| 로컬 | 운영 (Azure VM) |
|---|---|
| PostgreSQL 컨테이너 (`docker-compose.yml`) | PostgreSQL 컨테이너 (`deploy/compose.yml`, 데이터는 VM 디스크의 볼륨) |
| Redis 컨테이너 | 쓰지 않음 (서버가 아직 Redis를 쓰지 않음) |
| `http://localhost:8080` | Caddy가 HTTPS 인증서를 자동으로 받는 `https://<VM 이름>.<지역>.cloudapp.azure.com` |
