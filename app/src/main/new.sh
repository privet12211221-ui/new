#!/bin/bash

# Скрипт для автоматической отправки на GitHub с использованием токена
TOKEN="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"
USER="privet12211221-ui"
REPO="new"

echo "--- Настройка Git с использованием токена ---"

# 1. Устанавливаем URL, который включает токен для автоматического входа
git remote set-url origin "https://${USER}:${TOKEN}@github.com/${USER}/${REPO}.git"

# 2. Увеличиваем буфер для передачи данных
git config http.postBuffer 524288000

# 3. Удаляем тяжелые логи и кэш из индекса
git rm -r --cached .kotlin/ app/logs/ 2>/dev/null
git commit -m "Очистка перед финальным пушем" 2>/dev/null

echo "--- Начинаем отправку (Push) ---"
# 4. Принудительная отправка ветки main1
git push -f -u origin main1

echo "--- Готово! Проверьте результат здесь: https://github.com/${USER}/${REPO} ---"
