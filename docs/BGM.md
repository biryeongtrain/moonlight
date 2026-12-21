# 월광 소나타 · 1악장

루트비히 판 베토벤, 피아노 소나타 제14번 올림다단조 Op. 27 No. 2 《월광》, I. Adagio sostenuto. 피아노 연주는 폴 피트먼(Paul Pitman), 제작은 Musopen이다.

[Wikimedia Commons의 출처 및 권리 표시](https://commons.wikimedia.org/wiki/File:Ludwig_van_Beethoven_-_sonata_no._14_in_c_sharp_minor_%27moonlight%27,_op._27_no._2_-_i._adagio_sostenuto.ogg)에서 작곡과 녹음의 퍼블릭 도메인 표시를 각각 확인했다. [연주 원본](https://upload.wikimedia.org/wikipedia/commons/4/48/Ludwig_van_Beethoven_-_sonata_no._14_in_c_sharp_minor_%27moonlight%27%2C_op._27_no._2_-_i._adagio_sostenuto.ogg)의 SHA-256은 `035a31b8d67de4b0574110592a6f8ce2f6e51dfc7f884e16f918e47e327d7d66`이다. 프로젝트의 소프트웨어 라이선스는 이 녹음에 적용되지 않는다.

## 재생

- 클라이언트에서 음악 및 소리의 ‘주크박스/소리 블록’으로 조절한다. 기본 음악은 독립된 채널이므로 배경 음악이 겹치면 ‘음악’만 낮출 수 있다.
- `Moonlight`는 같은 접속에서 퍼즐을 다시 시작하거나 관전해도 `Sonata`를 유지한다. 방이나 관전 대상마다 재생 요청을 만들지 않는다. 접속을 끊으면 해당 재생 시계를 제거한다.
- Minecraft 26.3에서 최소 음량 인자는 원거리 수신자에게 명령을 전달할 때 사용된다. 모드에서는 `ClientboundSoundEntityPacket`을 수신자 본인에게만 보내며, 해당 플레이어를 음원 위치로 사용한다. `RECORDS` 채널, 음량 1, 피치 1이다. 믹서의 음량과 음소거는 존중한다.
- 반복 시점은 서버 틱 수와 무관하게 단조 시계로 계산한다. 각 반복 직전에 같은 수신자의 같은 이벤트만 정지한다. 서버 틱 지연, 통신과 디코딩 때문에 샘플 단위의 무간격 반복은 보장하지 않는다.

## 게임용 파일

서버와 클라이언트에 FFmpeg나 별도 음악 모드는 필요하지 않다. 저장소의 `assets/moonlight/sounds/music/adagio.ogg`를 Polymer가 합성한다. 서버에서 실제 생성한 팩을 사용한다.

첫 음을 보존하도록 앞 무음을 4.35초 줄였다. 8 dB의 고정 게인을 적용하고 시작 0.1초와 마지막 2초를 페이드 처리했다. 측정 결과는 -24.4 LUFS, 트루 피크 -5.6 dBTP다. Ogg Vorbis 44.1 kHz 스테레오 14,614,740프레임으로, 길이는 331.4초다.

원본을 `pitman.ogg`로 저장해 다음과 같이 변환할 수 있다. Ogg 스트림 일련번호와 인코더 버전에 따라 결과 해시는 달라질 수 있다.

```sh
ffmpeg -v error -i pitman.ogg \
  -af 'atrim=start=4.35:end=335.75,asetpts=PTS-STARTPTS,volume=8dB,afade=t=in:d=0.1,afade=t=out:st=329.4:d=2' \
  -c:a pcm_s24le -f wav - | \
oggenc -Q -q 6 -t 'Piano Sonata No. 14, Op. 27 No. 2 - I. Adagio sostenuto' \
  -a 'Paul Pitman' -c 'COMPOSER=Ludwig van Beethoven' -c 'LICENSE=Public Domain (Musopen)' \
  -c 'SOURCE=https://commons.wikimedia.org/wiki/File:Ludwig_van_Beethoven_-_sonata_no._14_in_c_sharp_minor_%27moonlight%27,_op._27_no._2_-_i._adagio_sostenuto.ogg' -o adagio.ogg -
```

현재 게임용 파일의 SHA-256은 `d74dc00bf4450bf4734cf352a78912737c0e67074c0dddff98a9e3ac36e6c589`이다. 음원을 교체하면 `Sonata.LENGTH_MS`와 파일 길이가 일치하는지 `SonataTest`로 확인한다.
