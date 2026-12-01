package com.example.plimap.domain.track.service.command;

import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.dto.request.TrackCommand;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;
import java.util.Collection;

public interface TrackCommandService {

    Track getOrCreateTrack(TrackCommand.Create command);

    PlaceTrack getOrCreatePlaceTrack(Place place, TrackCommand.Create command);

    // 남은 핀이 하나도 없는 곡을 소프트 삭제한다(정책 2-5). 같은 곡을 다시 등록하면 getOrCreatePlaceTrack이 복구한다.
    void deletePlaceTracksWithoutPins(Collection<Long> placeTrackIds);
}
