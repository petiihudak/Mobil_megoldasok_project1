package com.freefalldetector.app;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EventAdapter extends RecyclerView.Adapter<EventAdapter.EventViewHolder> {

    private final List<DetectedEvent> events = new ArrayList<>();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault());

    private static final int FREEFALL_COLOR = Color.parseColor("#FF8C00");
    private static final int IMPACT_COLOR   = Color.parseColor("#FF2222");

    public void addEvent(DetectedEvent event) {
        events.add(0, event);
        notifyItemInserted(0);
        if (events.size() > 100) {
            events.remove(events.size() - 1);
            notifyItemRemoved(events.size());
        }
    }

    public void clearEvents() {
        int size = events.size();
        events.clear();
        notifyItemRangeRemoved(0, size);
    }

    @NonNull
    @Override
    public EventViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_event, parent, false);
        return new EventViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull EventViewHolder holder, int position) {
        holder.bind(events.get(position));
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    class EventViewHolder extends RecyclerView.ViewHolder {
        private final View colorBar;
        private final TextView icon;
        private final TextView type;
        private final TextView time;
        private final TextView speed;

        EventViewHolder(@NonNull View itemView) {
            super(itemView);
            colorBar = itemView.findViewById(R.id.eventColorBar);
            icon     = itemView.findViewById(R.id.eventIcon);
            type     = itemView.findViewById(R.id.eventType);
            time     = itemView.findViewById(R.id.eventTime);
            speed    = itemView.findViewById(R.id.eventSpeed);
        }

        void bind(DetectedEvent event) {
            if (event.getType() == DetectedEvent.EventType.FREEFALL) {
                colorBar.setBackgroundColor(FREEFALL_COLOR);
                icon.setText("↓");
                icon.setTextColor(FREEFALL_COLOR);
                type.setText("SZABADESÉS");
                type.setTextColor(FREEFALL_COLOR);

                String durationStr = event.getDurationMs() > 0
                        ? "  |  " + event.getDurationMs() + " ms"
                        : "";
                time.setText(timeFormat.format(new Date(event.getTimestamp())) + durationStr);
                speed.setText(String.format(Locale.getDefault(), "%.2f", event.getAcceleration()));
                speed.setTextColor(FREEFALL_COLOR);

            } else {
                colorBar.setBackgroundColor(IMPACT_COLOR);
                icon.setText("!");
                icon.setTextColor(IMPACT_COLOR);
                type.setText("BECSAPÓDÁS");
                type.setTextColor(IMPACT_COLOR);
                time.setText(timeFormat.format(new Date(event.getTimestamp())));
                speed.setText(String.format(Locale.getDefault(), "%.2f", event.getAcceleration()));
                speed.setTextColor(IMPACT_COLOR);
            }
        }
    }
}
