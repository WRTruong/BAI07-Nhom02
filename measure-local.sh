#!/usr/bin/env bash
# Kich ban do thu tren localhost (chi de kiem thu, khong dung lam so lieu chinh thuc).
# So lieu chinh thuc phai do tren hai may qua ZeroTier (xem README).
# Cach dung:
#   ./measure-local.sh 15 3   # bat Clumsy Drop 15% cho TCP 6020 + UDP 6021 truoc khi chay
#   ./measure-local.sh 15 3 2 # chay tiep tu run 2 (giu cac dong da do)
#   ./measure-local.sh 0 3    # tat Clumsy truoc khi chay
# Ket qua ghi vao docs/measurements.csv, log vao docs/logs/.
set -u

LOSS="${1:-0}"
RUNS="${2:-3}"
START="${3:-1}"
BASE_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$BASE_DIR" || exit 1

if [ ! -f testdata/test50mb.bin ]; then
    echo "[MEASURE] Thieu testdata/test50mb.bin"
    exit 1
fi
if [ ! -f out/Main.class ]; then
    echo "[MEASURE] Chua build. Chay: javac --release 17 -encoding UTF-8 -d out src/*.java"
    exit 1
fi

mkdir -p docs/logs received/measure
CSV="docs/measurements.csv"

if [ "$LOSS" != "0" ]; then
    echo "[MEASURE] LUU Y: can bat Clumsy Drop ${LOSS}% cho TCP 6020 va UDP 6021 truoc khi chay."
else
    echo "[MEASURE] LUU Y: phai tat Clumsy truoc khi do muc 0%."
fi

run_once() {
    local mode="$1"
    local run="$2"
    local outdir="received/measure/${mode}-${LOSS}-${run}"
    local rlog="docs/logs/${mode}-${LOSS}-${run}-receiver.log"
    local slog="docs/logs/${mode}-${LOSS}-${run}-sender.log"
    local receiver_cmd sender_cmd rto

    rm -rf "$outdir"
    mkdir -p "$outdir"

    case "$mode" in
        tcp)
            rto=90
            receiver_cmd=(java -cp out Main --mode tcp-receiver --port 6020 --out "$outdir" --once)
            sender_cmd=(java -cp out Main --mode tcp-sender --host localhost --port 6020 --file testdata/test50mb.bin --loss "$LOSS" --csv "$CSV")
            ;;
        udp-sw)
            rto=360
            receiver_cmd=(java -cp out Main --mode udp-sw-receiver --port 6021 --out "$outdir" --simulate-loss 0 --once)
            sender_cmd=(java -cp out Main --mode udp-sw-sender --host localhost --port 6021 --file testdata/test50mb.bin --loss "$LOSS" --timeout 50 --csv "$CSV")
            ;;
        udp-gbn)
            rto=180
            receiver_cmd=(java -cp out Main --mode udp-gbn-receiver --port 6021 --out "$outdir" --simulate-loss 0 --once)
            sender_cmd=(java -cp out Main --mode udp-gbn-sender --host localhost --port 6021 --file testdata/test50mb.bin --window 8 --loss "$LOSS" --timeout 50 --csv "$CSV")
            ;;
        *)
            echo "[MEASURE] Mode khong hop le: $mode"
            return 1
            ;;
    esac

    echo "[MEASURE] Bat dau mode=$mode loss=$LOSS run=$run"
    timeout "${rto}s" "${receiver_cmd[@]}" > "$rlog" 2>&1 &
    local rpid=$!
    sleep 0.6
    timeout 240s "${sender_cmd[@]}" > "$slog" 2>&1
    local src=$?
    wait "$rpid"
    local rrc=$?

    if [ "$src" -ne 0 ] || [ "$rrc" -ne 0 ]; then
        echo "[MEASURE] LOI mode=$mode loss=$LOSS run=$run (sender=$src receiver=$rrc)"
        tail -8 "$slog"
        tail -8 "$rlog"
        return 1
    fi
    if ! cmp -s testdata/test50mb.bin "$outdir/test50mb.bin"; then
        echo "[MEASURE] LOI: SHA-256/byte khong khop mode=$mode run=$run"
        return 1
    fi
    grep -h "Ket qua:" "$slog" | tail -1
    echo "[MEASURE] OK mode=$mode loss=$LOSS run=$run"
    return 0
}

run_with_retry() {
    local mode="$1"
    local run="$2"
    local attempt=1
    while true; do
        if run_once "$mode" "$run"; then
            return 0
        fi
        if [ "$attempt" -ge 3 ]; then
            echo "[MEASURE] That bai sau $attempt lan: mode=$mode run=$run"
            return 1
        fi
        attempt=$((attempt + 1))
        echo "[MEASURE] Thu lai mode=$mode run=$run lan $attempt"
        sleep 1
    done
}

for run in $(seq "$START" "$RUNS"); do
    run_with_retry tcp "$run" || exit 1
    run_with_retry udp-sw "$run" || exit 1
    run_with_retry udp-gbn "$run" || exit 1
done

echo "[MEASURE] Hoan tat loss=$LOSS, $RUNS lan moi che do."
echo "[MEASURE] CSV: $CSV"
