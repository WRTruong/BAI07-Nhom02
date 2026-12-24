#!/usr/bin/env bash
# Chay tren MAY GUI (may A). Gui 3 lan (mac dinh) cho mot che do/muc mat goi.
# Ket qua duoc ghi vao docs/measurements.csv.
# Cach dung:
#   bash measure-two-sender.sh tcp 0
#   bash measure-two-sender.sh udp-sw 15
#   bash measure-two-sender.sh udp-gbn 15
#   bash measure-two-sender.sh <mode> <loss> [soLan] [lanBatDau] [timeoutMs]
set -u
set -o pipefail
cd "$(dirname "$0")" || exit 1

usage() {
    echo "Cach dung: bash measure-two-sender.sh <tcp|udp-sw|udp-gbn> <0|15> [soLan] [lanBatDau] [timeoutMs]"
    echo "  soLan     : mac dinh 3"
    echo "  lanBatDau : mac dinh 1; dung de chay lai tu lan bi loi"
    echo "  timeoutMs : mac dinh 500; chi ap dung cho UDP"
    echo "  HOST=may-nhan FILE=testdata/test50mb.bin co the doi bang bien moi truong"
}

MODE="${1:-}"
LOSS="${2:-}"
RUNS="${3:-3}"
START="${4:-1}"
TIMEOUT_MS="${5:-500}"
CSV="docs/measurements.csv"
HOST="${HOST:-may-nhan}"
FILE="${FILE:-testdata/test50mb.bin}"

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
        sender_mode=tcp-sender
        ;;
    udp-sw)
        port=6021
        sender_mode=udp-sw-sender
        ;;
    udp-gbn)
        port=6021
        sender_mode=udp-gbn-sender
        ;;
    *)
        usage
        exit 1
        ;;
esac

case "$LOSS" in
    0|15) ;;
    *)
        echo "[TWO-SEND] loss phai la 0 hoac 15."
        exit 1
        ;;
esac

is_posint() {
    case "$1" in
        ''|*[!0-9]*) return 1 ;;
        *) [ "$1" -ge 1 ] ;;
    esac
}

if ! is_posint "$RUNS" || ! is_posint "$START" || ! is_posint "$TIMEOUT_MS"; then
    echo "[TWO-SEND] soLan, lanBatDau va timeoutMs phai la so nguyen duong."
    exit 1
fi
if [ "$START" -gt "$RUNS" ]; then
    echo "[TWO-SEND] lanBatDau khong duoc lon hon soLan."
    exit 1
fi
if [ ! -f "$FILE" ]; then
    echo "[TWO-SEND] Khong tim thay tep: $FILE"
    exit 1
fi
if [ ! -f out/Main.class ]; then
    echo "[TWO-SEND] Chua build. Chay: javac --release 17 -encoding UTF-8 -d out src/*.java"
    exit 1
fi

mkdir -p docs/logs
if [ ! -f "$CSV" ]; then
    printf 'timestamp,mode,loss_percent,file,bytes,elapsed_ms,mb_per_s,mbps,retransmissions,total_packets,actual_loss_percent,window,status,sha256\n' > "$CSV"
fi

echo "[TWO-SEND] Che do: $MODE | muc mat goi: ${LOSS}% | host: $HOST | cong: $port"
echo "[TWO-SEND] So lan: $RUNS | bat dau tu lan: $START | timeout UDP: $TIMEOUT_MS ms"
if [ "$LOSS" = "0" ]; then
    echo "[TWO-SEND] Nhac: TAT Clumsy hoan toan truoc khi do muc 0%."
else
    echo "[TWO-SEND] Nhac: BAT Clumsy Drop 15% tren may A, loc outbound TCP 6020 + UDP 6021."
    printf "[TWO-SEND] Bam Enter khi Clumsy da Start... "
    read -r _ || true
fi

for run in $(seq "$START" "$RUNS"); do
    log="docs/logs/${MODE}-${LOSS}-sender-${run}.log"
    echo
    echo "[TWO-SEND] === $MODE ${LOSS}% lan $run/$RUNS ==="

    if [ "$MODE" = "tcp" ]; then
        cmd=(java -cp out Main --mode "$sender_mode" --host "$HOST" --port "$port" --file "$FILE" --loss "$LOSS" --csv "$CSV")
    elif [ "$MODE" = "udp-sw" ]; then
        cmd=(java -cp out Main --mode "$sender_mode" --host "$HOST" --port "$port" --file "$FILE" --timeout "$TIMEOUT_MS" --loss "$LOSS" --csv "$CSV")
    else
        cmd=(java -cp out Main --mode "$sender_mode" --host "$HOST" --port "$port" --file "$FILE" --window 8 --timeout "$TIMEOUT_MS" --loss "$LOSS" --csv "$CSV")
    fi

    if ! "${cmd[@]}" 2>&1 | tee "$log"; then
        echo "[TWO-SEND] LOI o lan $run. Xem log: $log"
        echo "[TWO-SEND] Chay lai tu lan loi: bash measure-two-sender.sh $MODE $LOSS $RUNS $run $TIMEOUT_MS"
        exit 1
    fi
done

echo
echo "[TWO-SEND] Hoan tat $MODE ${LOSS}% (lan $START..$RUNS)."
echo "[TWO-SEND] Kiem tra CSV: wc -l $CSV ; grep -c '\"OK\"' $CSV"
