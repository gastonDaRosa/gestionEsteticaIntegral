export default function PageHeading({ title, description }) {
  return (
    <div className="page-heading">
      <h1>{title}</h1>
      <p className="page-description">{description}</p>
    </div>
  );
}
