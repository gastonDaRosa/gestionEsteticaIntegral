import { bookingStatusInfo } from '../booking/bookingStatus.js';

export default function BookingStatus({ booking }) {
  const [title, description] = bookingStatusInfo(booking);
  return <div className="booking-status" role="status"><h2>{title}</h2><p>{description}</p></div>;
}
