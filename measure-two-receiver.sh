#!/usr/bin/env bash
# Chay tren MAY NHAN (may B) de nhan 3 lan gui cua mot che do/muc mat goi.
# Cach dung:
#   bash measure-two-receiver.sh tcp 0
#   bash measure-two-receiver.sh udp-sw 15
#   bash measure-two-receiver.sh udp-gbn 15
# Sau khi may A chay xong 3 lan, bam Ctrl+C de dung receiver.
set -u
cd "$(dirname "$0")" || exit 1

usage() {
    echo "Cach dung: bash measure-two-receiver.sh <tcp|udp-sw|udp-gbn> <0|15>"
    echo "  tcp    : cong TCP 6020"
    echo "  udp-sw : cong UDP 6021, UDP stop-and-wait"
    echo "  udp-gbn: cong UDP 6021, UDP Go-Back-N"
    echo "  loss   : 0 hoac 15 (chi de dat ten thu muc/ghi chu; Clumsy bat/tat thu cong)"
}

MODE="${1:-}"
LOSS="${2:-}"
if [ "$MODE" = "-h" ] || [ "$MODE" = "--help" ]; then
    usage
    exit 0
fi
if [ -z "$MODE" ] || [ -z "$LOSS" ]; then
    usage
    exit 1
fi

case "$MODE" in
    tcp)
        port=6020
        mode_arg=tcp-receiver
        ;;
    udp-sw)
        port=6021
        mode_arg=udp-sw-receiver
        ;;
    udp-gbn)
        port=6021
        mode_arg=udp-gbn-receiver
        ;;
    *)
        usage
        exit 1
        ;;
esac

case "$LOSS" in
    0|15) ;;
    *)
        echo "[TWO-RECV] loss phai la 0 hoac 15."
        exit 1
        ;;
esac

if [ ! -f out/Main.class ]; then
    echo "[TWO-RECV] Chua build. Chay: javac --release 17 -encoding UTF-8 -d out src/*.java"
    exit 1
fi

OUT="received/measure/${MODE}-${LOSS}"
LOG="docs/logs/${MODE}-${LOSS}-receiver.log"
mkdir -p "$OUT" docs/logs

echo "[TWO-RECV] Che do: $MODE | muc mat goi: ${LOSS}% | cong: $port"
echo "[TWO-RECV] Thu muc nhan: $OUT"
echo "[TWO-RECV] Cho 3 lan gui tu may A; bam Ctrl+C sau khi xong."
echo "[TWO-RECV] Log: $LOG"

if [ "$MODE" = "tcp" ]; then
    java -cp out Main --mode "$mode_arg" --port "$port" --out "$OUT" 2>&1 | tee "$LOG"
else
    java -cp out Main --mode "$mode_arg" --port "$port" --out "$OUT" --simulate-loss 0 2>&1 | tee "$LOG"
fi
