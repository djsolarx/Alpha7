import ccxt
import pandas as pd
import time
from datetime import datetime

# --- KONFIGURACJA ALPHA7 ---
SYMBOL = 'SOL/USDT'       # Instrument, który skanujemy (np. Solana)
TIMEFRAME = '5m'          # Interwał świec (5 minut)
ATR_PERIOD = 14           # Okres do wyliczenia zmienności (ATR)
ATR_MULTIPLIER = 2.0      # Mnożnik ATR dla Stop Lossa (im wyższy, tym luźniejszy SL)
MOMENTUM_PERIOD = 3       # Z ilu ostatnich świec liczymy pęd (3 * 5m = 15 minut)
MOMENTUM_THRESHOLD = 0.8  # Próg procentowy uznawany za "silne momentum" (np. 0.8%)

# Inicjalizacja połączenia z giełdą (tryb publiczny - nie wymaga kluczy API)
exchange = ccxt.binance({'enableRateLimit': True})

def calculate_indicators(df):
    """Oblicza True Range, ATR oraz Momentum"""
    # 1. Obliczanie True Range (rzeczywisty zasięg świecy)
    high_low = df['high'] - df['low']
    high_close = (df['high'] - df['close'].shift()).abs()
    low_close = (df['low'] - df['close'].shift()).abs()
    ranges = pd.concat([high_low, high_close, low_close], axis=1)
    true_range = ranges.max(axis=1)
    
    # 2. ATR (Średnia zmienność)
    df['atr'] = true_range.rolling(window=ATR_PERIOD).mean()
    
    # 3. Momentum (Procentowa zmiana ceny w zadanym okresie)
    df['momentum_pct'] = df['close'].pct_change(periods=MOMENTUM_PERIOD) * 100
    return df

# Zmienne do śledzenia "wirtualnej" pozycji
position_open = False
entry_price = 0
trailing_stop = 0

print(f"--- 🧠 Alpha7 Momentum Scanner (PoC) ---")
print(f"Monitoruję: {SYMBOL} | Interwał: {TIMEFRAME}")
print("Uruchamiam pętlę... (Naciśnij Ctrl+C aby zatrzymać)\n")

try:
    while True:
        # 1. Pobieranie najnowszych 50 świec
        ohlcv = exchange.fetch_ohlcv(SYMBOL, timeframe=TIMEFRAME, limit=50)
        df = pd.DataFrame(ohlcv, columns=['timestamp', 'open', 'high', 'low', 'close', 'volume'])
        
        # 2. Analiza (Matematyka)
        df = calculate_indicators(df)
        
        # Pobranie wartości z ostatniej (bieżącej) świecy
        last_row = df.iloc[-1]
        current_price = last_row['close']
        current_atr = last_row['atr']
        momentum = last_row['momentum_pct']
        
        # 3. Logika Momentum Stop Loss (Trailing)
        # Wzór: Obecna cena minus (Zmienność ATR * Mnożnik)
        dynamic_stop_loss = current_price - (current_atr * ATR_MULTIPLIER)
        
        # 4. Silnik Egzekucji i Zarządzania Ryzykiem
        if not position_open:
            # SZUKANIE OKAZJI (WEJŚCIE)
            if momentum >= MOMENTUM_THRESHOLD:
                position_open = True
                entry_price = current_price
                trailing_stop = dynamic_stop_loss
                print(f"[{datetime.now().strftime('%H:%M:%S')}] 🚀 WEJŚCIE (LONG)! Momentum: {momentum:.2f}% | Cena: {current_price}")
                print(f" -> Ustawiam początkowy ATR Stop Loss: {trailing_stop:.4f}")
        else:
            # ZARZĄDZANIE OTWARTĄ POZYCJĄ
            # Złota zasada Trailing Stop: Dla pozycji LONG stop loss może tylko ROSNĄĆ (podążać za ceną)
            if dynamic_stop_loss > trailing_stop:
                trailing_stop = dynamic_stop_loss
                # W trybie cichym aktualizujemy stop loss, aby nie spamować konsoli
            
            # Sprawdzenie, czy cena nie przebiła Stop Lossa w dół
            if current_price <= trailing_stop:
                profit_loss = ((current_price / entry_price) - 1) * 100
                print(f"[{datetime.now().strftime('%H:%M:%S')}] 🛑 MOMENTUM STOP LOSS AKTYWOWANY!")
                print(f" -> Zamykam pozycję po cenie: {current_price} (Wejście: {entry_price})")
                print(f" -> Wynik: {profit_loss:.2f}%\n")
                position_open = False
            
            # Opcjonalnie: Szybki Take Profit (np. +2%), żeby nie oddać zysków
            elif current_price >= entry_price * 1.02:
                print(f"[{datetime.now().strftime('%H:%M:%S')}] 🎯 TAKE PROFIT (+2%) ZREALIZOWANY!")
                position_open = False

        # 5. Dashboard w konsoli
        status = f"🟢 POZYCJA (SL: {trailing_stop:.4f})" if position_open else "🔍 SKANOWANIE RYNKU"
        print(f"[{datetime.now().strftime('%H:%M:%S')}] {SYMBOL} | Cena: {current_price:.4f} | Mom: {momentum:.2f}% | ATR: {current_atr:.4f} | Status: {status}")
        
        # Odczekaj przed kolejnym cyklem (np. 15 sekund)
        time.sleep(15)

except KeyboardInterrupt:
    print("\nZatrzymano skaner Alpha7.")