# Тень Евы 0.3.1

Первая версия без метки alpha. «Тень Евы» — Android-помощница с ручным запуском микрофона и офлайн-диктовкой после загрузки модели.

- Голосовые команды, последняя диктовка и виджеты на рабочем столе.
- Модели речи скачиваются отдельно. Для начала открой Настройки → Распознавание.
- Android 13 и новее; arm64-v8a и x86_64. Это APK для установки, не AAB.
- Голосовой блокнот: [Память Тени](https://github.com/jeronimo701/MemoryOfShadow) · [релизы](https://github.com/jeronimo701/MemoryOfShadow/releases).

Собственный код: MIT. Интерфейсы AIDL из Govorun Lite (Dmitrii Kiselev, amidexe); модель GigaAM от Sber/ai-sage, экспорт Altushkins, архив AndyShaman/BYDMate, движок sherpa-onnx/k2-fsa. Полные сведения находятся в THIRD-PARTY-NOTICES.md.

Блокнот записывает и проигрывает самостоятельно; для офлайн-расшифровки ему нужны Тень Евы и модель, скачанная в Тени.

## Благодарности и компоненты

- [Дмитрий Киселёв (amidexe)](https://github.com/amidexe/govorun-lite) — интерфейсы AIDL из «Говорун Lite»; их MIT-уведомление сохранено в исходниках.
- [Sber / ai-sage](https://huggingface.co/ai-sage/GigaAM-v4) — модель GigaAM.
- [k2-fsa / sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) — движок локального распознавания.
- [Altushkins](https://huggingface.co/Altushkins/GigaAM-v4-onnx) — экспорт GigaAM v4 в ONNX; [AndyShaman / BYDMate](https://github.com/AndyShaman/BYDMate/releases/tag/asr-gigaam-v4) — упаковка модели v4.

Собственный код — [MIT](https://github.com/jeronimo701/EvaShadow/blob/main/LICENSE). Условия для названия и графики описаны в [ASSET-NOTICE.md](https://github.com/jeronimo701/EvaShadow/blob/main/ASSET-NOTICE.md), сведения о сторонних компонентах — в [THIRD-PARTY-NOTICES.md](https://github.com/jeronimo701/EvaShadow/blob/main/THIRD-PARTY-NOTICES.md).


## Скриншоты

![Тень Евы](https://raw.githubusercontent.com/jeronimo701/EvaShadow/v0.3.1/docs/screenshots/eva-shadow-main.png)
![Тень Евы](https://raw.githubusercontent.com/jeronimo701/EvaShadow/v0.3.1/docs/screenshots/eva-shadow-about.png)
