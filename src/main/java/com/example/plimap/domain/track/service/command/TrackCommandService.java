package com.example.plimap.domain.track.service.command;

import com.example.plimap.domain.place.entity.Place;
import com.example.plimap.domain.track.dto.request.TrackCommand;
import com.example.plimap.domain.track.entity.PlaceTrack;
import com.example.plimap.domain.track.entity.Track;

public interface TrackCommandService {

    Track getOrCreateTrack(TrackCommand.Create command);

    PlaceTrack getOrCreatePlaceTrack(Place place, TrackCommand.Create command);
}
