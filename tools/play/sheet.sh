#!/bin/bash
# sheet.sh out crop columns pictures...: several pictures of a game in one, to be looked at together (ImageMagick)
# crops, in the 1600x900 window of the robot: 940x700+330+100 the apprentice's book   1100x740+250+80 the grimoire   1600x900+0+0 everything
o=$1; c=$2; n=$3; shift 3; magick montage "$@" -crop "$c" +repage -tile "${n}x" -geometry +3+3 "$o"
